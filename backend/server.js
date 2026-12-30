import { createServer } from "node:http";
import { handle } from "./worker.js";

createServer(async (req, res) => {
  try {
    const chunks = [];
    let size = 0;
    for await (const chunk of req) {
      size += chunk.length;
      if (size > 32_000) return res.writeHead(413).end();
      chunks.push(chunk);
    }
    const request = new Request(`http://localhost${req.url}`, {
      method: req.method,
      headers: { authorization: req.headers.authorization || "" },
      body: req.method === "POST" ? Buffer.concat(chunks) : undefined,
    });
    const response = await handle(request, process.env);
    res.writeHead(response.status, Object.fromEntries(response.headers));
    res.end(await response.text());
  } catch {
    res.writeHead(500).end();
  }
}).listen(process.env.PORT || 8787, () => console.log("FLOWDIVE backend listening"));
