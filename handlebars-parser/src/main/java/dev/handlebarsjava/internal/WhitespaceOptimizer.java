/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.internal;

import dev.handlebarsjava.parser.TemplateOpCode;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

public class WhitespaceOptimizer {

    private static final Pattern STANDALONE_LEFT = Pattern.compile("(^|\\n)(\\h*)\\z");
    private static final Pattern STANDALONE_RIGHT = Pattern.compile("^\\h*(?:\\r?\\n|\\z)");
    private static final Pattern STARTS_WITH_LINE_BREAK = Pattern.compile("^\\h*\\r?\\n");

    private record StripResult(List<TemplateOpCode> strippedBlock, String detectedIndent) {}

    private record OptSection(List<TemplateOpCode> optNodes, boolean tailStandalone) {}

    public static List<TemplateOpCode> optimize(List<TemplateOpCode> instructions) {
        return optimize(instructions, true, false, false, false, false, "", "", new Signatures());
    }

    private static List<TemplateOpCode> optimize(
            List<TemplateOpCode> instructions,
            boolean root,
            boolean inheritStripLeadingAll,
            boolean inheritStripTrailingAll,
            boolean inheritStandaloneLeading,
            boolean inheritStandaloneTrailing,
            String contextualPrefix,
            String contextualSuffix,
            Signatures signatures) {
        List<TemplateOpCode> result = new ArrayList<>();

        boolean pendingStripLeadingAll = inheritStripLeadingAll;
        boolean pendingStandaloneLeading = inheritStandaloneLeading;
        var pendingIndent = "";

        var right = new String[instructions.size() + 1];
        var left = isLastLineBlank(contextualPrefix);
        right[instructions.size()] = appendSignature("", contextualSuffix);
        for (int i = instructions.size() - 1; i >= 0; i--) {
            right[i] = appendSignature(signatures.of(instructions.get(i)).firstLine(), right[i + 1]);
        }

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
                    var textLast = signatures.of(current).lastLineBlank();
                    String originalLeft = lineLeft(textLast == null ? left : textLast);
                    String rightBoundary = appendSignature(signatures.tagBody(nextTag), right[i + 2]);
                    nextIsStandalone = isStandalone(nextTag, originalLeft, rightBoundary)
                            && (!isPartial(nextTag) || isOnlyTagOnLine(instructions, i + 1, root, signatures));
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

                String originalLeft = lineLeft(left);
                String rightBoundary = appendSignature(signatures.tagBody(current), right[i + 1]);

                boolean isCurrentStandalone = isStandalone(current, originalLeft, rightBoundary)
                        && (!isPartial(current) || isOnlyTagOnLine(instructions, i, root, signatures));
                pendingStandaloneLeading = isCurrentStandalone && !rightBoundary.isEmpty();
                String nextText = right[i + 1];

                switch (current) {
                    case TemplateOpCode.BranchBlock bb -> {
                        String truthyNextText = bb.falsyBranch().isEmpty()
                                ? nextText
                                : appendSignature(
                                        signatures.of(bb.falsyBranch()).firstLine(), contextualSuffix);
                        boolean truthyTailStripAll = !bb.falsyBranch().isEmpty() ? bb.elseLeft() : bb.closeLeft();

                        OptSection optTruthy = optimizeSection(
                                bb.truthyBranch(),
                                bb.openRight(),
                                truthyTailStripAll,
                                isCurrentStandalone,
                                originalLeft,
                                truthyNextText,
                                signatures);

                        boolean falsyHeadStripAll = bb.inverted() ? bb.openRight() : bb.elseRight();

                        OptSection optFalsy = optimizeSection(
                                bb.falsyBranch(),
                                falsyHeadStripAll,
                                bb.closeLeft(),
                                optTruthy.tailStandalone(),
                                originalLeft,
                                nextText,
                                signatures);

                        result.add(bb.withBranches(optTruthy.optNodes(), optFalsy.optNodes()));

                        boolean closingTagStandalone =
                                bb.falsyBranch().isEmpty() ? optTruthy.tailStandalone() : optFalsy.tailStandalone();
                        pendingStandaloneLeading = closingTagStandalone && !nextText.isEmpty();
                    }

                    case TemplateOpCode.InvokePartialBlock ipb -> {
                        OptSection optDef = optimizeSection(
                                ipb.defaultBlock(),
                                ipb.openRight(),
                                ipb.closeLeft(),
                                isCurrentStandalone,
                                "X",
                                nextText,
                                signatures);

                        // Only a tag alone on its line loses its indentation
                        boolean openTagEndsLine = !ipb.defaultBlock().isEmpty()
                                && ipb.defaultBlock().getFirst() instanceof TemplateOpCode.WriteText text
                                && STARTS_WITH_LINE_BREAK
                                        .matcher(text.content())
                                        .find();
                        if (!openTagEndsLine && !currentIndent.isEmpty()) {
                            result.add(new TemplateOpCode.WriteText(currentIndent));
                        }

                        result.add(ipb.withDefaultBlock(optDef.optNodes()));

                        pendingStandaloneLeading = optDef.tailStandalone() && !nextText.isEmpty();
                    }

                    case TemplateOpCode.DefineBlock db -> {
                        OptSection optDef = optimizeSection(
                                db.defaultContent(),
                                false,
                                false,
                                isCurrentStandalone,
                                originalLeft,
                                nextText,
                                signatures);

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
                                transferredBody, false, false, isCurrentStandalone, originalLeft, nextText, signatures);

                        StripResult stripRes = stripBaselineIndentation(optBody.optNodes(), isCurrentStandalone);

                        if (currentIndent != null && !currentIndent.isEmpty()) {
                            result.add(new TemplateOpCode.WriteText(currentIndent));
                        }

                        result.add(ip.withBody(stripRes.strippedBlock(), currentIndent));

                        pendingStandaloneLeading = optBody.tailStandalone() && !nextText.isEmpty();
                    }

                    case TemplateOpCode.DecoratorBlock db -> {
                        OptSection optBody = optimizeSection(
                                db.body(),
                                db.openRight(),
                                db.closeLeft(),
                                isCurrentStandalone,
                                originalLeft,
                                nextText,
                                signatures);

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
            // Inheritance can modify the current instruction's nested body during optimization.
            signatures.invalidate(current);
            var last = signatures.of(current).lastLineBlank();
            if (last != null) left = last;
        }
        return result;
    }

    private static OptSection optimizeSection(
            List<TemplateOpCode> body,
            boolean stripLeft,
            boolean stripRight,
            boolean headStandalone,
            String originalLeft,
            String nextText,
            Signatures signatures) {
        boolean tailStandalone =
                body.isEmpty() ? headStandalone : isStandaloneBoundary(body, originalLeft, nextText, signatures);

        List<TemplateOpCode> optBody = optimize(
                body, false, stripLeft, stripRight, headStandalone, tailStandalone, originalLeft, nextText, signatures);

        return new OptSection(optBody, tailStandalone);
    }

    private record Signature(String firstLine, Boolean lastLineBlank) {}

    private static final class Signatures {
        private final Map<TemplateOpCode, Signature> cache = new IdentityHashMap<>();

        private void invalidate(TemplateOpCode op) {
            cache.remove(op);
        }

        private Signature of(List<TemplateOpCode> instructions) {
            String first = "";
            Boolean last = null;
            for (var instruction : instructions) {
                var part = of(instruction);
                first = appendSignature(first, part.firstLine());
                if (part.lastLineBlank() != null) last = part.lastLineBlank();
            }
            return new Signature(first, last);
        }

        private Signature of(TemplateOpCode op) {
            var cached = cache.get(op);
            if (cached != null) return cached;
            var signature = switch (op) {
                case TemplateOpCode.WriteText ws ->
                    new Signature(appendSignature("", ws.content()), isLastLineBlank(ws.content()));
                case TemplateOpCode.BranchBlock bb -> {
                    var truthy = of(bb.truthyBranch());
                    var falsy = of(bb.falsyBranch());
                    yield new Signature(
                            appendSignature(truthy.firstLine(), falsy.firstLine()),
                            falsy.lastLineBlank() == null ? truthy.lastLineBlank() : falsy.lastLineBlank());
                }
                case TemplateOpCode.InvokePartialBlock ipb -> {
                    var body = of(ipb.defaultBlock());
                    yield new Signature(
                            appendSignature(body.firstLine(), "X"), Boolean.TRUE.equals(body.lastLineBlank()));
                }
                case TemplateOpCode.DefineBlock db -> of(db.defaultContent());
                case TemplateOpCode.InheritPartial ip -> of(ip.body());
                case TemplateOpCode.DecoratorBlock db -> of(db.body());
                case TemplateOpCode.InvokePartial ip -> new Signature("X", false);
                case TemplateOpCode.InvokeDecorator id -> new Signature("X", false);
                default ->
                    op instanceof TemplateOpCode.StandaloneTag ? new Signature("", null) : new Signature("X", false);
            };
            cache.put(op, signature);
            return signature;
        }

        private String tagBody(TemplateOpCode op) {
            return switch (op) {
                case TemplateOpCode.BranchBlock bb -> {
                    var truthy = of(bb.truthyBranch()).firstLine();
                    yield truthy.isEmpty() ? of(bb.falsyBranch()).firstLine() : truthy;
                }
                case TemplateOpCode.InvokePartialBlock ipb ->
                    appendSignature(of(ipb.defaultBlock()).firstLine(), "X");
                case TemplateOpCode.DefineBlock db -> of(db.defaultContent()).firstLine();
                case TemplateOpCode.InheritPartial ip -> of(ip.body()).firstLine();
                case TemplateOpCode.DecoratorBlock db -> of(db.body()).firstLine();
                default -> "";
            };
        }
    }

    /**
     * Keeps only the characters needed by STANDALONE_RIGHT, including whether the prefix was empty.
     * This bounded representation can be combined without copying an entire line of whitespace.
     */
    private static String appendSignature(String prefix, String text) {
        if (prefix.equals("X") || prefix.endsWith("\n")) return prefix;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (isHorizontalWhitespace(c)) {
                if (prefix.endsWith("\r")) return "X";
                if (prefix.isEmpty()) prefix = " ";
            } else if (c == '\r') {
                if (prefix.endsWith("\r")) return "X";
                prefix += '\r';
            } else if (c == '\n') {
                return prefix + '\n';
            } else {
                return "X";
            }
        }
        return prefix;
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

    private static Boolean isLastLineBlank(String content) {
        for (int i = content.length() - 1; i >= 0; i--) {
            char c = content.charAt(i);
            if (c == '\n') return true;
            if (!isHorizontalWhitespace(c)) return false;
        }
        return null;
    }

    private static String lineLeft(Boolean blank) {
        return blank == null || blank ? "" : "X";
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

    private static boolean isStandaloneBoundary(
            List<TemplateOpCode> branch, String contextualPrefix, String nextText, Signatures signatures) {
        if (branch.isEmpty()) return false;
        var last = signatures.of(branch).lastLineBlank();
        boolean leftIsClear = lineLeft(last == null ? isLastLineBlank(contextualPrefix) : last)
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

    private static boolean isPartial(TemplateOpCode op) {
        return op instanceof TemplateOpCode.InvokePartial || op instanceof TemplateOpCode.InvokePartialBlock;
    }

    /**
     * Partials write output, so other tags on the line, including those of the enclosing block, matter even
     * when they are blank.
     */
    private static boolean isOnlyTagOnLine(
            List<TemplateOpCode> instructions, int index, boolean root, Signatures signatures) {
        boolean leftIsClear = index == 0
                ? root
                : instructions.get(index - 1) instanceof TemplateOpCode.WriteText before
                        && (signatures.of(before).lastLineBlank() == null
                                ? root && index == 1
                                : signatures.of(before).lastLineBlank());
        if (!leftIsClear || instructions.get(index) instanceof TemplateOpCode.InvokePartialBlock) return leftIsClear;

        int last = instructions.size() - 1;
        if (index == last) return root;
        if (!(instructions.get(index + 1) instanceof TemplateOpCode.WriteText after)) return false;
        var line = signatures.of(after).firstLine();
        return line.endsWith("\n") || (root && index + 1 == last && line.isBlank());
    }

    private static boolean demandsStripLeft(TemplateOpCode op) {
        return switch (op) {
            case TemplateOpCode.ResolvePath rp -> rp.stripLeft();
            case TemplateOpCode.InvokeHelper ih -> ih.stripLeft();
            case TemplateOpCode.BranchBlock bb -> bb.openLeft();
            case TemplateOpCode.InvokePartial ip -> ip.stripLeft();
            case TemplateOpCode.InvokePartialBlock ipb -> ipb.openLeft();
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
            case TemplateOpCode.InvokePartialBlock ipb -> ipb.closeRight();
            case TemplateOpCode.Comment c -> c.stripRight();
            case TemplateOpCode.InvokeDecorator id -> id.stripRight();
            case TemplateOpCode.DecoratorBlock db -> db.closeRight();
            default -> false;
        };
    }
}
