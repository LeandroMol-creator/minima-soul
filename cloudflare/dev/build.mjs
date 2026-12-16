import fs from "node:fs";
const read=n=>fs.readFileSync(new URL(n,import.meta.url),"utf8");
fs.writeFileSync(new URL("worker.mjs",import.meta.url),read("server.mjs")+"\nconst panel="+JSON.stringify(read("index.html"))+";\nconst client="+JSON.stringify(read("app.js"))+";\n");
