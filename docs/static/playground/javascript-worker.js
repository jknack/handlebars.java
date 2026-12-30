self.onmessage = (event) => {
  let version;
  try {
    importScripts("https://cdn.jsdelivr.net/npm/handlebars@latest/dist/handlebars.min.js");
    version = Handlebars.VERSION;
    if (event.data.versionOnly) {
      self.postMessage({ version });
      return;
    }
    self.postMessage({ type: "version", version });
    const handlebars = Handlebars.create();
    const { template, inputJson, partialsJson, helpers } = event.data;
    const context = JSON.parse(inputJson);
    for (const [name, source] of Object.entries(JSON.parse(partialsJson))) {
      handlebars.registerPartial(name, source);
    }
    new Function("Handlebars", `"use strict";\n${helpers}`)(handlebars);
    self.postMessage({ output: handlebars.compile(template)(context), version });
  } catch (error) {
    self.postMessage({ error: error?.message || String(error) || "JavaScript rendering failed.", version });
  }
};
