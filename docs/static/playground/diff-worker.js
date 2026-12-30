self.onmessage = (event) => {
  try {
    importScripts("https://cdn.jsdelivr.net/npm/diff@8.0.2/dist/diff.min.js");
    const changes = Diff.diffChars(event.data.java, event.data.javascript, { timeout: 500 });
    if (!changes) throw new Error("Detailed comparison timed out.");
    self.postMessage({ changes });
  } catch (error) {
    self.postMessage({ error: error?.message || String(error) || "Detailed comparison failed." });
  }
};
