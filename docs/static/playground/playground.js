const template = document.querySelector("#playground-template");
const policy = document.querySelector("#playground-policy");
const policyDescription = document.querySelector("#playground-policy-description");
const context = document.querySelector("#playground-context");
const helperMethods = document.querySelector("#playground-helper-methods");
const javascriptHelpers = document.querySelector("#playground-javascript-helpers");
const partials = document.querySelector("#playground-partials");
const partialTemplate = document.querySelector("#playground-partial-template");
const fragment = document.querySelector("#playground-fragment");
const mobileFragment = document.querySelector("#playground-fragment-mobile");
const renderButton = document.querySelector("#playground-render");
const mobileRenderButton = document.querySelector("#playground-render-mobile");
const status = document.querySelector("#playground-status");
const mobileStatus = document.querySelector("#playground-mobile-status");
const javaVersion = document.querySelector("#playground-java-version");
const javascriptVersion = document.querySelector("#playground-javascript-version");
const output = document.querySelector("#playground-output");
const javascriptOutput = document.querySelector("#playground-javascript-output");
const comparisonStatus = document.querySelector("#playground-comparison-status");
const javaError = document.querySelector("#playground-java-error");
const javascriptError = document.querySelector("#playground-javascript-error");
const fragmentNote = document.querySelector("#playground-fragment-note");
const ast = document.querySelector("#playground-ast");
const diagnostics = document.querySelector("#playground-diagnostics");
const errorPanel = document.querySelector("#playground-error");
const storageWarning = document.querySelector("#playground-storage-warning");
const shareControls = [
  {
    button: document.querySelector("#playground-share"),
    status: document.querySelector("#playground-share-status"),
    field: document.querySelector("#playground-share-link-field"),
    link: document.querySelector("#playground-share-link"),
    issueButton: document.querySelector("#playground-issue"),
    issueLink: document.querySelector("#playground-issue-link"),
  },
  {
    button: document.querySelector("#playground-share-mobile"),
    status: document.querySelector("#playground-share-status-mobile"),
    field: document.querySelector("#playground-share-link-field-mobile"),
    link: document.querySelector("#playground-share-link-mobile"),
    issueButton: document.querySelector("#playground-issue-mobile"),
    issueLink: document.querySelector("#playground-issue-link-mobile"),
  },
];

template.value = `{{sayHi name}}`;
context.value = JSON.stringify({ name: "Handlebars.java" }, null, 2);
helperMethods.value = `static String sayHi(String value) {
    return "Hello " + value + "!";
}`;
javascriptHelpers.value = `Handlebars.registerHelper("sayHi", function (value) {
    return "Hello " + value + "!";
});`;

const handlebarsMode = { name: "handlebars", base: "text/html" };
const storageKey = "handlebars-java-playground:v1";
const sharePrefix = "#v1=";
const maxShareBytes = 1024 * 1024;
const maxShareHashLength = 128 * 1024;
const policyDescriptions = {
  trusted: "No template restrictions.",
  placeholders: "Only placeholders and comments; no helpers, partials, or sections.",
  mustache: "Mustache-style syntax and partials; no helpers.",
  builtins: "Built-in helpers and sections; no custom helpers or partials.",
};
let editorsReady = false;
let saveTimer;
let savePending = false;
let sharedReviewRequired = false;
let importedShareHash = location.hash.startsWith(sharePrefix);
let lastJavaReport = null;
let issuePreparing = false;

function setShareStatus(message) {
  for (const control of shareControls) control.status.textContent = message;
}

function canReportIssue() {
  return !rendering && !issuePreparing && comparisonStatus.dataset.state === "different"
    && lastJavaReport?.inputs === JSON.stringify(currentInputs());
}

function updateIssueButtons() {
  const enabled = canReportIssue();
  for (const control of shareControls) {
    control.issueButton.disabled = !enabled;
    control.issueButton.title = enabled ? "Report issue on GitHub"
      : "Available when the current rendered outputs differ";
  }
}

function currentInputs() {
  return {
    version: 1,
    template: template.value,
    policy: policy.value,
    context: context.value,
    helperMethods: helperMethods.value,
    javascriptHelpers: javascriptHelpers.value,
    fragment: fragment.value,
    partials: Array.from(partials.querySelectorAll(".playground__partial"), (entry) => ({
      name: entry.querySelector(".playground__partial-name").value,
      source: entry.querySelector(".playground__partial-source").value,
    })),
    reviewRequired: sharedReviewRequired,
  };
}

function saveInputs() {
  clearTimeout(saveTimer);
  if (!savePending) return;
  try {
    localStorage.setItem(storageKey, JSON.stringify(currentInputs()));
    savePending = false;
    storageWarning.hidden = true;
  } catch (error) {
    storageWarning.textContent = "Your playground inputs could not be saved in this browser.";
    storageWarning.hidden = false;
  }
}

function scheduleSave() {
  if (importedShareHash && location.hash.startsWith(sharePrefix)) {
    history.replaceState(history.state, "", location.pathname + location.search);
  }
  importedShareHash = false;
  for (const control of shareControls) {
    control.field.hidden = true;
    control.issueLink.hidden = true;
  }
  setShareStatus("");
  updateIssueButtons();
  savePending = true;
  clearTimeout(saveTimer);
  saveTimer = setTimeout(saveInputs, 250);
}

function applyInputs(saved) {
  if (!saved || typeof saved !== "object" || saved.version !== 1
      || [saved.template, saved.context, saved.helperMethods, saved.javascriptHelpers, saved.fragment]
        .some((value) => typeof value !== "string")
      || (saved.policy !== undefined
        && (typeof saved.policy !== "string" || !Object.hasOwn(policyDescriptions, saved.policy)))
      || (saved.reviewRequired !== undefined && typeof saved.reviewRequired !== "boolean")
      || !Array.isArray(saved.partials)
      || saved.partials.some((partial) => !partial || typeof partial.name !== "string"
        || typeof partial.source !== "string")) {
    throw new Error("Invalid saved playground inputs.");
  }
  template.value = saved.template;
  policy.value = saved.policy ?? "trusted";
  context.value = saved.context;
  helperMethods.value = saved.helperMethods;
  javascriptHelpers.value = saved.javascriptHelpers;
  fragment.value = saved.fragment;
  mobileFragment.value = saved.fragment;
  sharedReviewRequired = saved.reviewRequired === true;
  for (const partial of saved.partials) addPartial(partial.name, partial.source, false);
}

function restoreInputs() {
  try {
    const raw = localStorage.getItem(storageKey);
    if (raw === null) return;
    applyInputs(JSON.parse(raw));
  } catch (error) {
    storageWarning.textContent = "Saved playground inputs could not be restored in this browser.";
    storageWarning.hidden = false;
  }
}

async function readLimited(stream, limit) {
  const reader = stream.getReader();
  const chunks = [];
  let size = 0;
  while (true) {
    const { value, done } = await reader.read();
    if (done) break;
    size += value.byteLength;
    if (size > limit) {
      await reader.cancel();
      throw new Error("The shared inputs are too large.");
    }
    chunks.push(value);
  }
  const bytes = new Uint8Array(size);
  let offset = 0;
  for (const chunk of chunks) {
    bytes.set(chunk, offset);
    offset += chunk.byteLength;
  }
  return bytes;
}

async function encodeShare(saved) {
  const compact = {};
  if (saved.template) compact.t = saved.template;
  if (saved.context !== "{}") compact.i = saved.context;
  if (saved.partials.length) {
    const partialMap = Object.create(null);
    for (const { name, source } of saved.partials) partialMap[name] = source;
    const names = Object.keys(partialMap);
    compact.p = names.length === saved.partials.length
      && names.every((name, index) => name === saved.partials[index].name)
      ? partialMap : saved.partials.map(({ name, source }) => [name, source]);
  }
  if (saved.helperMethods) compact.j = saved.helperMethods;
  if (saved.javascriptHelpers) compact.js = saved.javascriptHelpers;
  const options = {};
  if (saved.policy !== "trusted") options.policy = saved.policy;
  if (saved.fragment) options.fragment = saved.fragment;
  if (Object.keys(options).length) compact.o = options;
  const input = new TextEncoder().encode(JSON.stringify(compact));
  if (input.length > maxShareBytes) throw new Error("The inputs are too large to share in a URL.");
  const bytes = await readLimited(new Blob([input]).stream()
    .pipeThrough(new CompressionStream("deflate-raw")), maxShareHashLength);
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  const encoded = btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
  if (encoded.length > maxShareHashLength) throw new Error("The inputs are too large to share in a URL.");
  return sharePrefix + encoded;
}

async function decodeShare(hash) {
  const encoded = hash.slice(sharePrefix.length);
  if (!encoded || encoded.length > maxShareHashLength || !/^[A-Za-z0-9_-]+$/.test(encoded)) {
    throw new Error("The share link is invalid or too large.");
  }
  const raw = encoded.replace(/-/g, "+").replace(/_/g, "/");
  const binary = atob(raw + "=".repeat((4 - raw.length % 4) % 4));
  const bytes = Uint8Array.from(binary, (character) => character.charCodeAt(0));
  const decoded = await readLimited(new Blob([bytes]).stream()
    .pipeThrough(new DecompressionStream("deflate-raw")), maxShareBytes);
  const compact = JSON.parse(new TextDecoder("utf-8", { fatal: true }).decode(decoded));
  if (!compact || typeof compact !== "object" || Array.isArray(compact)
      || (compact.o !== undefined
        && (!compact.o || typeof compact.o !== "object" || Array.isArray(compact.o)))) {
    throw new Error("The share link has invalid inputs.");
  }
  const options = compact.o ?? {};
  let sharedPartials = compact.p === undefined ? [] : compact.p;
  if (!Array.isArray(sharedPartials) && sharedPartials && typeof sharedPartials === "object") {
    sharedPartials = Object.entries(sharedPartials);
  }
  if (!Array.isArray(sharedPartials)
      || sharedPartials.some((partial) => !Array.isArray(partial) || partial.length !== 2
        || partial.some((value) => typeof value !== "string"))) {
    throw new Error("The share link has invalid partials.");
  }
  return {
    version: 1,
    template: compact.t === undefined ? "" : compact.t,
    context: compact.i === undefined ? "{}" : compact.i,
    helperMethods: compact.j === undefined ? "" : compact.j,
    javascriptHelpers: compact.js === undefined ? "" : compact.js,
    fragment: options.fragment === undefined ? "" : options.fragment,
    policy: options.policy === undefined ? "trusted" : options.policy,
    partials: sharedPartials.map(([name, source]) => ({ name, source })),
    reviewRequired: true,
  };
}

function setupEditor(textarea, mode) {
  const focused = document.activeElement === textarea;
  const start = textarea.selectionStart;
  const end = textarea.selectionEnd;
  const backward = textarea.selectionDirection === "backward";
  const scrollTop = textarea.scrollTop;
  const scrollLeft = textarea.scrollLeft;
  const editor = CodeMirror.fromTextArea(textarea, {
    mode,
    lineWrapping: true,
    extraKeys: {
      "Ctrl-Enter": () => renderTemplate(),
      "Cmd-Enter": () => renderTemplate(),
    },
  });
  editor.getInputField().setAttribute("aria-label", textarea.getAttribute("aria-label"));
  editor.on("change", () => {
    editor.save();
    scheduleSave();
  });
  if (focused) {
    const doc = editor.getDoc();
    doc.setSelection(doc.posFromIndex(backward ? end : start), doc.posFromIndex(backward ? start : end));
    editor.focus();
  }
  editor.scrollTo(scrollLeft, scrollTop);
}

function addPartial(nameValue = "", sourceValue = "", focus = true) {
  const entry = partialTemplate.content.firstElementChild.cloneNode(true);
  const name = entry.querySelector(".playground__partial-name");
  const source = entry.querySelector(".playground__partial-source");
  const remove = entry.querySelector(".playground__remove-partial");
  name.value = nameValue;
  source.value = sourceValue;
  function updateRemoveLabel() {
    remove.setAttribute("aria-label", name.value.trim() ? `Remove partial ${name.value.trim()}` : "Remove partial");
  }
  name.addEventListener("input", () => {
    updateRemoveLabel();
    scheduleSave();
  });
  source.addEventListener("input", scheduleSave);
  updateRemoveLabel();
  remove.addEventListener("click", () => {
    entry.querySelector(".CodeMirror")?.CodeMirror.toTextArea();
    entry.remove();
    scheduleSave();
    document.querySelector("#playground-add-partial").focus();
  });
  partials.append(entry);
  if (editorsReady) setupEditor(source, handlebarsMode);
  if (focus) {
    scheduleSave();
    name.focus();
  }
}

function partialsJson() {
  const values = Object.create(null);
  for (const entry of partials.querySelectorAll(".playground__partial")) {
    const nameInput = entry.querySelector(".playground__partial-name");
    const name = nameInput.value.trim();
    if (!name || Object.hasOwn(values, name)) {
      nameInput.focus();
      throw new Error(name ? `Duplicate partial name: ${name}` : "Each partial must have a name.");
    }
    values[name] = entry.querySelector(".playground__partial-source").value;
  }
  return JSON.stringify(values);
}

async function loadEditors() {
  const cdn = "https://cdnjs.cloudflare.com/ajax/libs/codemirror/5.65.20";
  function loadScript(path) {
    return new Promise((resolve, reject) => {
      const script = document.createElement("script");
      script.src = `${cdn}/${path}`;
      script.onload = resolve;
      script.onerror = () => reject(new Error(`Unable to load code editor: ${path}`));
      document.head.append(script);
    });
  }

  function loadStylesheet(path) {
    return new Promise((resolve, reject) => {
      const link = document.createElement("link");
      link.rel = "stylesheet";
      link.href = `${cdn}/${path}`;
      link.onload = resolve;
      link.onerror = () => reject(new Error(`Unable to load code editor stylesheet: ${path}`));
      document.head.append(link);
    });
  }

  await Promise.all([loadStylesheet("codemirror.min.css"), loadScript("codemirror.min.js")]);
  await Promise.all([
    loadScript("mode/xml/xml.min.js"),
    loadScript("mode/javascript/javascript.min.js"),
    loadScript("mode/clike/clike.min.js"),
    loadScript("addon/mode/simple.min.js"),
    loadScript("addon/mode/multiplex.min.js"),
  ]);
  await loadScript("mode/handlebars/handlebars.min.js");

  for (const [textarea, mode] of [
    [template, handlebarsMode],
    [context, { name: "javascript", json: true }],
    [helperMethods, "text/x-java"],
    [javascriptHelpers, "javascript"],
    ...Array.from(partials.querySelectorAll(".playground__partial-source"), (source) => [source, handlebarsMode]),
  ]) {
    setupEditor(textarea, mode);
  }
  editorsReady = true;
}

if (importedShareHash) {
  try {
    applyInputs(await decodeShare(location.hash));
    setShareStatus("Shared inputs loaded. Review the helpers before rendering.");
  } catch (error) {
    setShareStatus(`Unable to load share link: ${error?.message || String(error)}`);
    restoreInputs();
  }
} else {
  restoreInputs();
}
function updatePolicyDescription() {
  policyDescription.textContent = `Template Policy: ${policyDescriptions[policy.value]} Handlebars.java only.`;
}
updatePolicyDescription();
policy.addEventListener("change", () => {
  updatePolicyDescription();
  scheduleSave();
});
for (const textarea of [template, context, helperMethods, javascriptHelpers]) {
  textarea.addEventListener("input", scheduleSave);
}
window.addEventListener("pagehide", saveInputs);
loadEditors().catch((error) => console.warn(error));
fragment.addEventListener("input", () => {
  mobileFragment.value = fragment.value;
  scheduleSave();
});
mobileFragment.addEventListener("input", () => {
  fragment.value = mobileFragment.value;
  scheduleSave();
});
document.querySelector("#playground-add-partial").addEventListener("click", () => addPartial());
document.querySelector("#playground-view-results").addEventListener("click", (event) => {
  if (!location.hash.startsWith(sharePrefix)) return;
  event.preventDefault();
  const results = document.querySelector("#playground-results");
  results.scrollIntoView();
  results.focus({ preventScroll: true });
});
window.addEventListener("hashchange", () => {
  if (location.hash.startsWith(sharePrefix)) location.reload();
});
async function shareInputs(activeControl) {
  for (const control of shareControls) {
    control.button.disabled = true;
    control.field.hidden = true;
  }
  setShareStatus("Creating share link…");
  try {
    const url = new URL(location.href);
    url.hash = await encodeShare(currentInputs());
    for (const control of shareControls) {
      control.link.value = url.href;
      control.field.hidden = false;
    }
    try {
      if (!navigator.clipboard?.writeText) throw new Error("Clipboard is unavailable.");
      await navigator.clipboard.writeText(url.href);
      setShareStatus("Share link copied. Anyone with the link can read the inputs.");
    } catch (error) {
      setShareStatus("Could not copy the link. Select it below and copy it manually.");
      activeControl.link.focus();
      activeControl.link.select();
    }
  } catch (error) {
    setShareStatus(`Unable to create share link: ${error?.message || String(error)}`);
  } finally {
    for (const control of shareControls) control.button.disabled = false;
  }
}
for (const control of shareControls) {
  control.button.addEventListener("click", () => shareInputs(control));
}

async function createIssueUrl(inputs, renderReport) {
  const url = new URL("https://github.com/jknack/handlebars.java/issues/new");
  url.searchParams.set("template", "template_issue.yml");
  const version = javaVersion.textContent.trim().match(/^v?([45])\./);
  if (version) url.searchParams.set("handlebars_version", `${version[1]}.x`);
  const omitted = [];
  const actualOutput = renderReport?.output ?? null;
  const expectedOutput = renderReport?.javascript && !renderReport.javascript.error
    ? renderReport.javascript.value : null;
  let playgroundUrl;
  try {
    const hash = await encodeShare(inputs);
    playgroundUrl = new URL(location.href);
    playgroundUrl.hash = hash;
  } catch (error) {
    omitted.push(`Playground link unavailable: ${error?.message || String(error)}`);
  }
  for (const [key, value, label] of [
    ["playground", playgroundUrl?.href, "Playground link"],
    ["template_source", inputs.template, "Template"],
    ["input", inputs.context, "Input JSON"],
    ["actual_output", actualOutput, "Actual output"],
    ["expected_output", expectedOutput, "Expected output"],
  ]) {
    if (!value) continue;
    url.searchParams.set(key, value);
    if (url.href.length > 6500) {
      url.searchParams.delete(key);
      omitted.push(`${label} was too large to prefill`);
    }
  }
  const details = [
    `Handlebars.java site version: ${javaVersion.textContent.trim()}`,
    `Template policy: ${inputs.policy}`,
  ];
  if (actualOutput === null) details.push("Render the current inputs to provide actual output.");
  if (renderReport?.javascript) {
    details.push(`Handlebars.js version: ${renderReport.javascript.version}`);
    if (renderReport.javascript.error) {
      const error = `Handlebars.js error:\n${renderReport.javascript.value}`;
      url.searchParams.set("additional_details", [...details, error].join("\n\n"));
      if (url.href.length <= 6900) details.push(error);
      else omitted.push("Handlebars.js error was too large to prefill");
    }
  }
  if (omitted.length) details.push(`${omitted.join(". ")}. Copy missing details from the playground.`);
  url.searchParams.set("additional_details", details.join("\n"));
  return { url, omitted };
}

async function reportIssue() {
  if (!canReportIssue()) return;
  issuePreparing = true;
  updateIssueButtons();
  const inputs = currentInputs();
  const renderReport = lastJavaReport && lastJavaReport.inputs === JSON.stringify(inputs) ? lastJavaReport : null;
  let issueWindow = null;
  try {
    issueWindow = window.open("about:blank", "_blank");
    if (issueWindow) issueWindow.opener = null;
  } catch (error) {
    if (issueWindow) issueWindow.close();
    issueWindow = null;
  }
  for (const control of shareControls) {
    control.issueLink.hidden = true;
  }
  setShareStatus("Preparing GitHub issue…");
  try {
    const { url, omitted } = await createIssueUrl(inputs, renderReport);
    if (JSON.stringify(currentInputs()) !== JSON.stringify(inputs)) {
      if (issueWindow && !issueWindow.closed) issueWindow.close();
      setShareStatus("Inputs changed while preparing the issue. Please try again.");
      return;
    }
    for (const control of shareControls) {
      control.issueLink.href = url.href;
      control.issueLink.hidden = false;
    }
    let opened = false;
    try {
      if (issueWindow && !issueWindow.closed) {
        issueWindow.location.replace(url.href);
        opened = true;
      }
    } catch (error) {
      if (issueWindow && !issueWindow.closed) issueWindow.close();
    }
    const message = opened ? "GitHub issue opened. Review the details before submitting."
      : "Could not open GitHub automatically. Use the issue link below.";
    setShareStatus(omitted.length ? `${message} Some details need to be copied manually.` : message);
  } catch (error) {
    if (issueWindow && !issueWindow.closed) issueWindow.close();
    setShareStatus(`Unable to prepare GitHub issue: ${error?.message || String(error)}`);
  } finally {
    issuePreparing = false;
    updateIssueButtons();
  }
}
for (const control of shareControls) {
  control.issueButton.addEventListener("click", reportIssue);
}
for (const tablist of document.querySelectorAll(".playground__tabs")) {
  const tabs = Array.from(tablist.querySelectorAll('[role="tab"]'));
  function selectTab(selected) {
    for (const tab of tabs) {
      const active = tab === selected;
      tab.setAttribute("aria-selected", String(active));
      tab.tabIndex = active ? 0 : -1;
      const panel = document.getElementById(tab.getAttribute("aria-controls"));
      panel.hidden = !active;
      if (active) panel.querySelectorAll(".CodeMirror").forEach((element) => element.CodeMirror.refresh());
    }
  }

  for (const tab of tabs) {
    tab.addEventListener("click", () => selectTab(tab));
    tab.addEventListener("keydown", (event) => {
      const index = tabs.indexOf(tab);
      let next;
      if (event.key === "ArrowRight") next = (index + 1) % tabs.length;
      else if (event.key === "ArrowLeft") next = (index + tabs.length - 1) % tabs.length;
      else if (event.key === "Home") next = 0;
      else if (event.key === "End") next = tabs.length - 1;
      else return;
      event.preventDefault();
      selectTab(tabs[next]);
      tabs[next].focus();
    });
  }
}

function setStatus(message) {
  status.textContent = message;
  mobileStatus.textContent = message;
}

function setRenderingDisabled(disabled) {
  renderButton.disabled = disabled;
  mobileRenderButton.disabled = disabled;
  updateIssueButtons();
}

function showError(message) {
  errorPanel.textContent = message;
  errorPanel.hidden = !message;
}

function showResultError(element, message) {
  element.textContent = message;
  element.hidden = !message;
}

const changedWhitespace = / +|\t|\r\n|\r|\n|\u00a0/g;
const maxDiffDecorations = 10000;

function appendChangedText(content, text, markWhitespace) {
  const changed = document.createElement("span");
  changed.className = "playground__diff-change";
  if (!markWhitespace) {
    changed.textContent = text;
    content.append(changed);
    return;
  }
  let offset = 0;
  for (const match of text.matchAll(changedWhitespace)) {
    const index = match.index;
    changed.append(document.createTextNode(text.slice(offset, index)));
    const whitespace = document.createElement("span");
    const value = match[0];
    whitespace.className = value[0] === " " || value === "\u00a0" ? "playground__whitespace-space"
      : value === "\t" ? "playground__whitespace-tab" : "playground__whitespace-newline";
    whitespace.title = value === "\u00a0" ? "Non-breaking space" : value[0] === " " ? "Space"
      : value === "\t" ? "Tab" : value === "\r" ? "Carriage return" : "Line break";
    whitespace.textContent = value;
    changed.append(whitespace);
    offset = index + value.length;
  }
  changed.append(document.createTextNode(text.slice(offset)));
  content.append(changed);
}

function appendGap(content) {
  const gap = document.createElement("span");
  gap.className = "playground__diff-gap";
  gap.setAttribute("role", "img");
  gap.setAttribute("aria-label", "No corresponding characters in this output");
  content.append(gap);
}

function displayDifferences(changes, markWhitespace = true) {
  const javaContent = document.createDocumentFragment();
  const javascriptContent = document.createDocumentFragment();
  let removed = "";
  let added = "";
  function flush() {
    if (!removed && !added) return;
    if (removed) appendChangedText(javaContent, removed, markWhitespace);
    else appendGap(javaContent);
    if (added) appendChangedText(javascriptContent, added, markWhitespace);
    else appendGap(javascriptContent);
    removed = "";
    added = "";
  }
  for (const change of changes) {
    if (change.removed) removed += change.value;
    else if (change.added) added += change.value;
    else {
      flush();
      javaContent.append(document.createTextNode(change.value));
      javascriptContent.append(document.createTextNode(change.value));
    }
  }
  flush();
  output.replaceChildren(javaContent);
  javascriptOutput.replaceChildren(javascriptContent);
}

function fitsDecorationLimit(changes) {
  if (changes.length > maxDiffDecorations) return false;
  let count = changes.length;
  for (const change of changes) {
    if (change.added || change.removed) {
      for (const match of change.value.matchAll(changedWhitespace)) {
        if (++count > maxDiffDecorations) return false;
      }
    }
  }
  return true;
}

function setComparison(state, message) {
  comparisonStatus.dataset.state = state;
  comparisonStatus.textContent = message;
  output.dataset.state = state;
  javascriptOutput.dataset.state = state;
}

function coarseDifferences(javaText, javascriptText) {
  let start = 0;
  let javaEnd = javaText.length;
  let javascriptEnd = javascriptText.length;
  while (start < javaEnd && start < javascriptEnd && javaText[start] === javascriptText[start]) start++;
  const isHigh = (code) => code >= 0xd800 && code <= 0xdbff;
  const isLow = (code) => code >= 0xdc00 && code <= 0xdfff;
  if (start && isHigh(javaText.charCodeAt(start - 1))
      && (isLow(javaText.charCodeAt(start)) || isLow(javascriptText.charCodeAt(start)))) start--;
  while (javaEnd > start && javascriptEnd > start
      && javaText[javaEnd - 1] === javascriptText[javascriptEnd - 1]) {
    javaEnd--;
    javascriptEnd--;
  }
  if (isLow(javaText.charCodeAt(javaEnd))
      && (isHigh(javaText.charCodeAt(javaEnd - 1)) || isHigh(javascriptText.charCodeAt(javascriptEnd - 1)))) {
    javaEnd++;
    javascriptEnd++;
  }
  return [
    { value: javaText.slice(0, start) },
    { value: javaText.slice(start, javaEnd), removed: true },
    { value: javascriptText.slice(start, javascriptEnd), added: true },
    { value: javaText.slice(javaEnd) },
  ];
}

async function compareOutputs() {
  const javaText = output.textContent;
  const javascriptText = javascriptOutput.textContent;
  if (javaText === javascriptText) {
    setComparison("match", "Match — outputs are identical");
    return;
  }
  setComparison("different", "Different — comparing outputs…");
  try {
    const result = await runWorker("diff-worker.js", { java: javaText, javascript: javascriptText },
      5000, "Detailed comparison timed out.");
    if (result?.error) throw new Error(result.error);
    if (!Array.isArray(result?.changes)
        || result.changes.some((change) => typeof change.value !== "string")
        || result.changes.filter((change) => !change.added).map((change) => change.value).join("") !== javaText
        || result.changes.filter((change) => !change.removed).map((change) => change.value).join("") !== javascriptText) {
      throw new Error("Detailed comparison returned an invalid response.");
    }
    if (fitsDecorationLimit(result.changes)) {
      displayDifferences(result.changes);
      setComparison("different", "Different — changed text and whitespace are highlighted");
    } else {
      displayDifferences(coarseDifferences(javaText, javascriptText), false);
      setComparison("different", "Different — approximate highlighting (too many changes to mark individually)");
    }
  } catch (error) {
    console.warn("Detailed output comparison failed:", error);
    const changes = coarseDifferences(javaText, javascriptText);
    const markWhitespace = fitsDecorationLimit(changes);
    displayDifferences(changes, markWhitespace);
    setComparison("different", markWhitespace
      ? "Different — approximate highlighting (detailed comparison unavailable)"
      : "Different — approximate highlighting (detailed comparison unavailable; whitespace markers omitted)");
  }
}

function renderDiagnostics(found) {
  diagnostics.replaceChildren();
  document.querySelector("#playground-diagnostics-tab").textContent = `Java diagnostics (${found.length})`;
  for (const finding of found) {
    const item = document.createElement("li");
    item.dataset.severity = finding.severity;
    item.textContent = `${finding.severity.toUpperCase()} ${finding.rule} (${finding.line}:${finding.column}) ${finding.message}`;
    diagnostics.append(item);
  }
  if (found.length === 0) {
    const empty = document.createElement("li");
    empty.textContent = "No findings";
    diagnostics.append(empty);
  }
}

let Playground;
let javaInitializationError;
let initialized = false;
let rendering = false;
let javascriptVersionRequest = 0;
let javascriptVersionApplied = 0;

async function initialize() {
  loadJavaScriptVersion();
  try {
    setStatus("Starting Java 21 runtime…");
    await cheerpjInit({ version: 21, status: "none", javaProperties: ["java.awt.headless=true"] });
    setStatus("Loading Handlebars.java…");
    const library = await cheerpjRunLibrary("/app/playground/handlebars-playground.jar");
    Playground = await library.dev.handlebarsjava.playground.Playground;
    setStatus(`Ready · Handlebars.java ${javaVersion.textContent} · Ctrl/Cmd+Enter to render`);
  } catch (error) {
    javaInitializationError = error?.message ?? String(error);
  }
  initialized = true;
  if (sharedReviewRequired) {
    setStatus("Shared inputs loaded · Review helpers, then press Render");
    setRenderingDisabled(false);
  } else {
    await renderTemplate();
  }
}

function runWorker(path, payload, timeout, timeoutMessage, onVersion) {
  return new Promise((resolve, reject) => {
    const workerUrl = new URL(path, import.meta.url);
    workerUrl.search = new URL(import.meta.url).search;
    const worker = new Worker(workerUrl);
    const timer = setTimeout(() => finish(reject, new Error(timeoutMessage)), timeout);
    function finish(callback, value) {
      clearTimeout(timer);
      worker.terminate();
      callback(value);
    }
    worker.onmessage = (event) => {
      if (event.data?.type === "version" && onVersion) onVersion(event.data.version);
      else finish(resolve, event.data);
    };
    worker.onerror = (event) => finish(reject, new Error(event.message || "Worker failed."));
    worker.onmessageerror = () => finish(reject, new Error("Worker returned an invalid response."));
    try {
      worker.postMessage(payload);
    } catch (error) {
      finish(reject, error);
    }
  });
}

async function loadJavaScriptVersion() {
  const request = ++javascriptVersionRequest;
  javascriptVersion.textContent = "Loading…";
  try {
    const result = await runWorker("./javascript-worker.js", { versionOnly: true },
      30000, "Loading Handlebars.js timed out.");
    if (result?.error) throw new Error(result.error);
    if (typeof result?.version !== "string" || !result.version) {
      throw new Error("Handlebars.js did not report its version.");
    }
    publishJavaScriptVersion(request, `v${result.version}`);
  } catch (error) {
    publishJavaScriptVersion(request, `Unavailable: ${error?.message || String(error)}`);
  }
}

function publishJavaScriptVersion(request, value) {
  if (request >= javascriptVersionApplied) {
    javascriptVersionApplied = request;
    javascriptVersion.textContent = value;
  }
}

function renderJavaScript(templateSource, inputJson, partialsSource, helperSource, onVersion) {
  return runWorker("./javascript-worker.js",
    { template: templateSource, inputJson, partialsJson: partialsSource, helpers: helperSource },
    30000, "JavaScript rendering timed out.", onVersion);
}

async function renderJava(templateSource, inputJson, partialsSource, options, helperSource) {
  if (!Playground) {
    showResultError(javaError, `Handlebars.java could not start: ${javaInitializationError}`);
    return { ok: false };
  }
  try {
    const json = await Playground.render(
      templateSource,
      inputJson,
      partialsSource,
      JSON.stringify(options),
      helperSource,
    );
    const result = JSON.parse(json);
    output.textContent = result.output ?? "";
    ast.textContent = result.ast ?? "";
    renderDiagnostics(result.diagnostics ?? []);
    if (result.error) {
      showResultError(javaError, `${result.error.message}`);
      return { ok: false };
    }
    return { ok: true, durationMs: result.durationMs };
  } catch (error) {
    showResultError(javaError, error?.message ?? String(error));
    return { ok: false };
  }
}

async function renderJavaScriptResult(templateSource, inputJson, partialsSource, helperSource) {
  const request = ++javascriptVersionRequest;
  let versionLoaded = false;
  function reportVersion(version) {
    if (typeof version === "string" && version) {
      versionLoaded = true;
      publishJavaScriptVersion(request, `v${version}`);
    }
  }
  try {
    const result = await renderJavaScript(templateSource, inputJson, partialsSource, helperSource, reportVersion);
    reportVersion(result?.version);
    if (typeof result?.error === "string") {
      if (!versionLoaded) publishJavaScriptVersion(request, `Unavailable: ${result.error || "JavaScript rendering failed."}`);
      showResultError(javascriptError, result.error || "JavaScript rendering failed.");
      return false;
    }
    if (!versionLoaded) publishJavaScriptVersion(request, "Unavailable: Handlebars.js did not report its version.");
    if (typeof result?.output !== "string") throw new Error("JavaScript worker returned an invalid response.");
    javascriptOutput.textContent = result.output;
    return true;
  } catch (error) {
    if (!versionLoaded) publishJavaScriptVersion(request, `Unavailable: ${error?.message || String(error)}`);
    showResultError(javascriptError, error?.message ?? String(error));
    return false;
  }
}

async function renderTemplate() {
  if (!initialized || rendering) return;
  if (sharedReviewRequired) {
    sharedReviewRequired = false;
    scheduleSave();
  }
  rendering = true;
  lastJavaReport = null;
  for (const control of shareControls) control.issueLink.hidden = true;
  setRenderingDisabled(true);
  setStatus("Rendering…");
  showError("");
  showResultError(javaError, "");
  showResultError(javascriptError, "");
  output.textContent = "";
  javascriptOutput.textContent = "";
  setComparison("unavailable", "Comparison unavailable");
  ast.textContent = "";
  diagnostics.replaceChildren();
  document.querySelector("#playground-diagnostics-tab").textContent = "Java diagnostics";
  const fragmentName = fragment.value.trim();
  fragmentNote.hidden = !fragmentName;
  const inputs = JSON.stringify(currentInputs());
  try {
    const partialsSource = partialsJson();
    const templateSource = template.value;
    const inputJson = context.value;
    const [javaResult, javascriptOk] = await Promise.all([
      renderJava(templateSource, inputJson, partialsSource, { fragment: fragmentName, policy: policy.value }, helperMethods.value)
        .then((result) => {
          lastJavaReport = { inputs, output: result.ok ? output.textContent || "[empty output]" : javaError.textContent };
          return result;
        }),
      renderJavaScriptResult(templateSource, inputJson, partialsSource, javascriptHelpers.value),
    ]);
    if (lastJavaReport?.inputs === inputs) {
      lastJavaReport.javascript = {
        version: javascriptVersion.textContent,
        error: !javascriptOk,
        value: javascriptOk ? javascriptOutput.textContent || "[empty output]" : javascriptError.textContent,
      };
    }
    setStatus(javaResult.ok && javascriptOk
      ? `Java: ${Number(javaResult.durationMs).toFixed(2)} ms · JavaScript rendered`
      : "One or more renders failed");
    if (javaResult.ok && javascriptOk) await compareOutputs();
  } catch (error) {
    showError(error?.message ?? String(error));
    lastJavaReport = { inputs, output: `Playground error: ${error?.message ?? String(error)}` };
    setStatus("Render failed");
  } finally {
    rendering = false;
    setRenderingDisabled(false);
  }
}

renderButton.addEventListener("click", renderTemplate);
mobileRenderButton.addEventListener("click", renderTemplate);
document.querySelector(".playground").addEventListener("keydown", (event) => {
  if (event.target.matches("textarea") && !event.target.closest(".CodeMirror") &&
      (event.ctrlKey || event.metaKey) && event.key === "Enter") {
    event.preventDefault();
    renderTemplate();
  }
});

initialize();
