/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.internal;

import dev.handlebarsjava.parser.TemplateOpCode;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public class WhitespaceOptimizer {

    private static final Pattern STANDALONE_LEFT = Pattern.compile("(^|\\n)(\\h*)\\z");
    private static final Pattern STANDALONE_RIGHT = Pattern.compile("^\\h*(?:\\r?\\n|\\z)");

    private record StripResult(List<TemplateOpCode> strippedBlock, String detectedIndent) {}

    private record OptSection(List<TemplateOpCode> optNodes, boolean tailStandalone) {}

    public static List<TemplateOpCode> optimize(List<TemplateOpCode> instructions) {
        return optimize(instructions, false, false, false, false, "", "");
    }

    private static List<TemplateOpCode> optimize(
            List<TemplateOpCode> instructions,
            boolean inheritStripLeadingAll,
            boolean inheritStripTrailingAll,
            boolean inheritStandaloneLeading,
            boolean inheritStandaloneTrailing,
            String contextualPrefix,
            String contextualSuffix) {
        List<TemplateOpCode> result = new ArrayList<>();

        boolean pendingStripLeadingAll = inheritStripLeadingAll;
        boolean pendingStandaloneLeading = inheritStandaloneLeading;
        var pendingIndent = "";

        for (int i = 0; i < instructions.size(); i++) {
            var current = instructions.get(i);

            var currentIndent = pendingIndent;
            pendingIndent = "";

            if (current instanceof TemplateOpCode.WriteText ws) {
                var content = ws.content();

                if (pendingStripLeadingAll) {
                    content = content.replaceAll("^\\s+", "");
                    pendingStripLeadingAll = false;
                    pendingStandaloneLeading = false;
                } else if (pendingStandaloneLeading) {
                    // FIX 2: Strip BOTH the horizontal spaces and the optional following newline
                    content = content.replaceFirst("^\\h*(?:\\r?\\n)?", "");
                    pendingStandaloneLeading = false;
                }

                boolean nextDemandsStripAll = (i + 1 < instructions.size())
                        ? demandsStripLeft(instructions.get(i + 1))
                        : inheritStripTrailingAll;

                boolean nextIsStandalone = false;
                if (i + 1 < instructions.size()) {
                    var nextTag = instructions.get(i + 1);
                    String originalLeft = getOriginalLineLeftBefore(instructions, i + 1, contextualPrefix);
                    String rightBoundary = getTagRightBoundary(nextTag, instructions, i + 1, contextualSuffix);
                    nextIsStandalone = isStandalone(nextTag, originalLeft, rightBoundary);
                }

                if (nextDemandsStripAll) {
                    content = content.replaceAll("\\s+$", "");
                } else if (nextIsStandalone || (inheritStandaloneTrailing && i == instructions.size() - 1)) {
                    int stripLen = 0;
                    int matchIdx = content.length() - 1;

                    while (matchIdx >= 0) {
                        char c = content.charAt(matchIdx);
                        if (c == '\t' || Character.isSpaceChar(c)) {
                            stripLen++;
                            matchIdx--;
                        } else {
                            break;
                        }
                    }

                    if (stripLen > 0) {
                        pendingIndent = content.substring(content.length() - stripLen);
                    }
                    content = content.substring(0, content.length() - stripLen);
                }

                if (!content.isEmpty()) {
                    result.add(new TemplateOpCode.WriteText(content));
                }
            } else {
                pendingStripLeadingAll = demandsStripRight(current);

                String originalLeft = getOriginalLineLeftBefore(instructions, i, contextualPrefix);
                String rightBoundary = getTagRightBoundary(current, instructions, i, contextualSuffix);

                boolean isCurrentStandalone = isStandalone(current, originalLeft, rightBoundary);
                pendingStandaloneLeading = isCurrentStandalone && !rightBoundary.isEmpty();
                String nextText = getNextTextToNewline(instructions, i, contextualSuffix);

                switch (current) {
                    case TemplateOpCode.BranchBlock bb -> {
                        String truthyNextText = bb.falsyBranch().isEmpty()
                                ? nextText
                                : getFirstTextToNewline(bb.falsyBranch(), contextualSuffix);
                        boolean truthyTailStripAll = !bb.falsyBranch().isEmpty() ? bb.elseLeft() : bb.closeLeft();

                        OptSection optTruthy = optimizeSection(
                                bb.truthyBranch(),
                                bb.openRight(),
                                truthyTailStripAll,
                                isCurrentStandalone,
                                originalLeft,
                                truthyNextText);

                        boolean falsyHeadStripAll = bb.inverted() ? bb.openRight() : bb.elseRight();

                        OptSection optFalsy = optimizeSection(
                                bb.falsyBranch(),
                                falsyHeadStripAll,
                                bb.closeLeft(),
                                optTruthy.tailStandalone(),
                                originalLeft,
                                nextText);

                        result.add(bb.withBranches(optTruthy.optNodes(), optFalsy.optNodes()));

                        boolean closingTagStandalone =
                                bb.falsyBranch().isEmpty() ? optTruthy.tailStandalone() : optFalsy.tailStandalone();
                        pendingStandaloneLeading = closingTagStandalone && !nextText.isEmpty();
                    }

                    case TemplateOpCode.InvokePartialBlock ipb -> {
                        OptSection optDef = optimizeSection(
                                ipb.defaultBlock(), false, false, isCurrentStandalone, originalLeft, nextText);

                        if (currentIndent != null && !currentIndent.isEmpty()) {
                            result.add(new TemplateOpCode.WriteText(currentIndent));
                        }

                        result.add(ipb.withDefaultBlock(optDef.optNodes()));

                        pendingStandaloneLeading = optDef.tailStandalone() && !nextText.isEmpty();
                    }

                    case TemplateOpCode.DefineBlock db -> {
                        OptSection optDef = optimizeSection(
                                db.defaultContent(), false, false, isCurrentStandalone, originalLeft, nextText);

                        StripResult stripRes = stripBaselineIndentation(optDef.optNodes(), isCurrentStandalone);

                        var resolvedIndent = currentIndent;
                        if (resolvedIndent.isEmpty()
                                && !stripRes.detectedIndent().isEmpty()) {
                            resolvedIndent = stripRes.detectedIndent();
                        }

                        result.add(db.withDefaultContent(stripRes.strippedBlock(), resolvedIndent));

                        pendingStandaloneLeading = optDef.tailStandalone() && !nextText.isEmpty();
                    }

                    case TemplateOpCode.InheritPartial ip -> {
                        List<TemplateOpCode> ipBody = ip.body();
                        List<TemplateOpCode> transferredBody = new ArrayList<>();
                        for (int j = 0; j < ipBody.size(); j++) {
                            var child = ipBody.get(j);
                            if (child instanceof TemplateOpCode.DefineBlock db
                                    && j + 1 < ipBody.size()
                                    && ipBody.get(j + 1) instanceof TemplateOpCode.WriteText nextWs) {
                                var nextContent = nextWs.content();
                                if (nextContent.startsWith("\n") || nextContent.startsWith("\r\n")) {
                                    String newline = nextContent.startsWith("\r\n") ? "\r\n" : "\n";
                                    var remainder = nextContent.substring(newline.length());

                                    List<TemplateOpCode> newDefaultContent = new ArrayList<>(db.defaultContent());
                                    newDefaultContent.add(new TemplateOpCode.WriteText(newline));

                                    child = db.withDefaultContent(newDefaultContent);

                                    if (remainder.isEmpty()) {
                                        j++;
                                    } else {
                                        ipBody.set(j + 1, new TemplateOpCode.WriteText(remainder));
                                    }
                                }
                            }
                            transferredBody.add(child);
                        }

                        OptSection optBody = optimizeSection(
                                transferredBody, false, false, isCurrentStandalone, originalLeft, nextText);

                        StripResult stripRes = stripBaselineIndentation(optBody.optNodes(), isCurrentStandalone);

                        if (currentIndent != null && !currentIndent.isEmpty()) {
                            result.add(new TemplateOpCode.WriteText(currentIndent));
                        }

                        result.add(ip.withBody(stripRes.strippedBlock(), currentIndent));

                        pendingStandaloneLeading = optBody.tailStandalone() && !nextText.isEmpty();
                    }

                    case TemplateOpCode.DecoratorBlock db -> {
                        OptSection optBody =
                                optimizeSection(db.body(), false, false, isCurrentStandalone, originalLeft, nextText);

                        result.add(db.withBody(optBody.optNodes()));

                        pendingStandaloneLeading = optBody.tailStandalone() && !nextText.isEmpty();
                    }

                    case TemplateOpCode.InvokePartial ip -> {
                        if (currentIndent != null && !currentIndent.isEmpty()) {
                            result.add(new TemplateOpCode.WriteText(currentIndent));
                        }
                        result.add(ip.withIndent(currentIndent));
                        pendingStandaloneLeading = isCurrentStandalone && !rightBoundary.isEmpty();
                    }

                    default -> {
                        result.add(current);
                        if (current instanceof TemplateOpCode.InvokeDecorator) {
                            pendingStandaloneLeading = isCurrentStandalone && !rightBoundary.isEmpty();
                        }
                    }
                }
            }
        }
        return result;
    }

    private static OptSection optimizeSection(
            List<TemplateOpCode> body,
            boolean stripLeft,
            boolean stripRight,
            boolean headStandalone,
            String originalLeft,
            String nextText) {
        boolean tailStandalone = body.isEmpty() ? headStandalone : isStandaloneBoundary(body, originalLeft, nextText);

        List<TemplateOpCode> optBody =
                optimize(body, stripLeft, stripRight, headStandalone, tailStandalone, originalLeft, nextText);

        return new OptSection(optBody, tailStandalone);
    }

    /*
     * Standalone detection only asks whether the text around a tag, up to the nearest newline, is blank. The
     * methods below stop as soon as that is known, instead of collecting all the text before or after every
     * instruction, which made parsing quadratic.
     */

    /** Appends static text to {@code sb} and returns true once a newline or a non-blank character is in it. */
    private static boolean appendStaticTextSignature(List<TemplateOpCode> instructions, StringBuilder sb) {
        for (TemplateOpCode op : instructions) {
            boolean decided = switch (op) {
                case TemplateOpCode.WriteText ws -> appendUntilDecided(ws.content(), sb);
                case TemplateOpCode.BranchBlock bb ->
                    appendStaticTextSignature(bb.truthyBranch(), sb) || appendStaticTextSignature(bb.falsyBranch(), sb);
                case TemplateOpCode.InvokePartialBlock ipb -> appendStaticTextSignature(ipb.defaultBlock(), sb);
                case TemplateOpCode.DefineBlock db -> appendStaticTextSignature(db.defaultContent(), sb);
                case TemplateOpCode.InheritPartial ip -> appendStaticTextSignature(ip.body(), sb);
                case TemplateOpCode.DecoratorBlock db -> appendStaticTextSignature(db.body(), sb);
                case TemplateOpCode.InvokePartial ip -> appendUntilDecided("X", sb);
                case TemplateOpCode.InvokeDecorator id -> appendUntilDecided("X", sb);
                default -> !(op instanceof TemplateOpCode.StandaloneTag) && appendUntilDecided("X", sb);
            };
            if (decided) return true;
        }
        return false;
    }

    private static boolean appendUntilDecided(String content, StringBuilder sb) {
        for (int i = 0; i < content.length(); i++) {
            char c = content.charAt(i);
            sb.append(c);
            if (c != '\r' && !isHorizontalWhitespace(c)) return true;
        }
        return false;
    }

    /** The same characters as {@code \\h} in the standalone patterns. */
    private static boolean isHorizontalWhitespace(char c) {
        return c == ' '
                || c == '\t'
                || c == '\u00A0'
                || c == '\u1680'
                || c == '\u180E'
                || (c >= '\u2000' && c <= '\u200A')
                || c == '\u202F'
                || c == '\u205F'
                || c == '\u3000';
    }

    /**
     * Looks backwards for the start of the current line. Returns null if the instructions have neither a newline
     * nor a non-blank character, otherwise whether the last line is blank.
     */
    private static Boolean isLastLineBlank(List<TemplateOpCode> instructions) {
        for (int i = instructions.size() - 1; i >= 0; i--) {
            var op = instructions.get(i);
            Boolean blank = switch (op) {
                case TemplateOpCode.WriteText ws -> isLastLineBlank(ws.content());
                case TemplateOpCode.BranchBlock bb -> {
                    var falsy = isLastLineBlank(bb.falsyBranch());
                    yield falsy != null ? falsy : isLastLineBlank(bb.truthyBranch());
                }
                case TemplateOpCode.InvokePartialBlock ipb -> isLastLineBlank(ipb.defaultBlock());
                case TemplateOpCode.DefineBlock db -> isLastLineBlank(db.defaultContent());
                case TemplateOpCode.InheritPartial ip -> isLastLineBlank(ip.body());
                case TemplateOpCode.DecoratorBlock db -> isLastLineBlank(db.body());
                case TemplateOpCode.InvokePartial ip -> Boolean.FALSE;
                case TemplateOpCode.InvokeDecorator id -> Boolean.FALSE;
                default -> op instanceof TemplateOpCode.StandaloneTag ? null : Boolean.FALSE;
            };
            if (blank != null) return blank;
        }
        return null;
    }

    private static Boolean isLastLineBlank(String content) {
        for (int i = content.length() - 1; i >= 0; i--) {
            char c = content.charAt(i);
            if (c == '\n') return true;
            if (!isHorizontalWhitespace(c)) return false;
        }
        return null;
    }

    /** A stand-in for the text on the current line before {@code instructions[index]}: blank or not. */
    private static String getOriginalLineLeftBefore(
            List<TemplateOpCode> instructions, int index, String contextualPrefix) {
        var blank = isLastLineBlank(instructions.subList(0, index));
        if (blank == null) blank = isLastLineBlank(contextualPrefix);
        return blank == null || blank ? "" : "X";
    }

    private static String getNextTextToNewline(
            List<TemplateOpCode> instructions, int currentIndex, String contextualSuffix) {
        var sb = new StringBuilder();
        if (!appendStaticTextSignature(instructions.subList(currentIndex + 1, instructions.size()), sb)) {
            appendUntilDecided(contextualSuffix, sb);
        }
        return sb.toString();
    }

    private static String getTagRightBoundary(
            TemplateOpCode tag, List<TemplateOpCode> instructions, int tagIndex, String contextualSuffix) {
        var sb = new StringBuilder();

        boolean decided = switch (tag) {
            case TemplateOpCode.BranchBlock bb -> {
                boolean truthy = appendStaticTextSignature(bb.truthyBranch(), sb);
                yield sb.isEmpty() ? appendStaticTextSignature(bb.falsyBranch(), sb) : truthy;
            }
            case TemplateOpCode.InvokePartialBlock ipb -> appendStaticTextSignature(ipb.defaultBlock(), sb);
            case TemplateOpCode.DefineBlock db -> appendStaticTextSignature(db.defaultContent(), sb);
            case TemplateOpCode.InheritPartial ip -> appendStaticTextSignature(ip.body(), sb);
            case TemplateOpCode.DecoratorBlock db -> appendStaticTextSignature(db.body(), sb);
            case null, default -> false;
        };

        if (!decided && !appendStaticTextSignature(instructions.subList(tagIndex + 1, instructions.size()), sb)) {
            appendUntilDecided(contextualSuffix, sb);
        }
        return sb.toString();
    }

    private static StripResult stripBaselineIndentation(List<TemplateOpCode> block, boolean isStandalone) {
        if (block == null || block.isEmpty()) return new StripResult(block, "");

        var fullText = new StringBuilder();
        for (TemplateOpCode op : block) {
            if (op instanceof TemplateOpCode.WriteText ws) fullText.append(ws.content());
            else fullText.append('\uFFFF');
        }

        var text = fullText.toString();
        int minIndent = Integer.MAX_VALUE;
        var sampleIndent = "";

        if (isStandalone) {
            int firstLineEnd = text.indexOf('\n');
            String firstLine = firstLineEnd == -1 ? text : text.substring(0, firstLineEnd);
            int firstIndent = 0;
            while (firstIndent < firstLine.length()
                    && (firstLine.charAt(firstIndent) == ' ' || firstLine.charAt(firstIndent) == '\t')) {
                firstIndent++;
            }
            if (firstIndent < firstLine.length() && firstLine.charAt(firstIndent) != '\uFFFF') {
                minIndent = firstIndent;
                sampleIndent = firstLine.substring(0, firstIndent);
            }
        }

        var m = Pattern.compile("(?<=\\n)(.*)").matcher(text);
        while (m.find()) {
            var line = m.group(1);
            int indent = 0;
            while (indent < line.length() && (line.charAt(indent) == ' ' || line.charAt(indent) == '\t')) {
                indent++;
            }
            if (indent < line.length() && line.charAt(indent) != '\uFFFF') {
                if (indent < minIndent) {
                    minIndent = indent;
                    sampleIndent = line.substring(0, indent);
                }
            }
        }

        if (minIndent == 0 || minIndent == Integer.MAX_VALUE) return new StripResult(block, "");

        List<TemplateOpCode> stripped = new ArrayList<>();
        var regex = "(?<=\\n)[ \\t]{1," + minIndent + "}";
        var startRegex = "^[ \\t]{1," + minIndent + "}";

        boolean isFirst = true;
        for (TemplateOpCode op : block) {
            if (op instanceof TemplateOpCode.WriteText ws) {
                var s = ws.content().replaceAll(regex, "");
                if (isFirst && isStandalone) {
                    s = s.replaceAll(startRegex, "");
                }
                stripped.add(new TemplateOpCode.WriteText(s));
                if (!s.isEmpty()) isFirst = false;
            } else {
                stripped.add(op);
                isFirst = false;
            }
        }
        return new StripResult(stripped, sampleIndent);
    }

    private static boolean isStandaloneBoundary(List<TemplateOpCode> branch, String contextualPrefix, String nextText) {
        if (branch.isEmpty()) return false;
        boolean leftIsClear = getOriginalLineLeftBefore(branch, branch.size(), contextualPrefix)
                .isEmpty();
        boolean rightIsClear = nextText == null
                || nextText.isEmpty()
                || STANDALONE_RIGHT.matcher(nextText).find();
        return leftIsClear && rightIsClear;
    }

    private static boolean isStandalone(TemplateOpCode op, String prevText, String nextText) {
        if (!(op instanceof TemplateOpCode.StandaloneTag)) return false;
        boolean leftIsClear = prevText == null
                || prevText.isEmpty()
                || STANDALONE_LEFT.matcher(prevText).find();
        boolean rightIsClear = nextText == null
                || nextText.isEmpty()
                || STANDALONE_RIGHT.matcher(nextText).find();
        return leftIsClear && rightIsClear;
    }

    private static String getFirstTextToNewline(List<TemplateOpCode> instructions, String contextualSuffix) {
        return getNextTextToNewline(instructions, -1, contextualSuffix);
    }

    private static boolean demandsStripLeft(TemplateOpCode op) {
        return switch (op) {
            case TemplateOpCode.ResolvePath rp -> rp.stripLeft();
            case TemplateOpCode.InvokeHelper ih -> ih.stripLeft();
            case TemplateOpCode.BranchBlock bb -> bb.openLeft();
            case TemplateOpCode.InvokePartial ip -> ip.stripLeft();
            case TemplateOpCode.InvokePartialBlock ipb -> ipb.stripLeft();
            case TemplateOpCode.Comment c -> c.stripLeft();
            case TemplateOpCode.InvokeDecorator id -> id.stripLeft();
            case TemplateOpCode.DecoratorBlock db -> db.openLeft();
            default -> false;
        };
    }

    private static boolean demandsStripRight(TemplateOpCode op) {
        return switch (op) {
            case TemplateOpCode.ResolvePath rp -> rp.stripRight();
            case TemplateOpCode.InvokeHelper ih -> ih.stripRight();
            case TemplateOpCode.BranchBlock bb -> bb.closeRight();
            case TemplateOpCode.InvokePartial ip -> ip.stripRight();
            case TemplateOpCode.InvokePartialBlock ipb -> ipb.stripRight();
            case TemplateOpCode.Comment c -> c.stripRight();
            case TemplateOpCode.InvokeDecorator id -> id.stripRight();
            case TemplateOpCode.DecoratorBlock db -> db.closeRight();
            default -> false;
        };
    }
}
