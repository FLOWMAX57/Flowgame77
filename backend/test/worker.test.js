import test from "node:test";
import assert from "node:assert/strict";
import { handle } from "../worker.js";

const env = { GEMINI_API_KEY: "secret-key", APP_TOKEN: "a".repeat(32) };
const post = (token, body = {}) =>
  new Request("http://x/token", { method: "POST", headers: { authorization: `Bearer ${token}` }, body: JSON.stringify(body) });

test("rejects a wrong app token", async () => {
  assert.equal((await handle(post("nope"), env)).status, 401);
});

test("returns a locked single-use token without leaking the key", async () => {
  let sent;
  const fake = async (_url, init) => {
    sent = JSON.parse(init.body);
    return Response.json({ name: "auth_tokens/abc" });
  };
  const response = await handle(post(env.APP_TOKEN, { language: "ar" }), env, fake);
  const text = await response.text();
  assert.equal(response.status, 200);
  assert.equal(sent.uses, 1);
  assert.ok(sent.bidiGenerateContentSetup.tools[0].functionDeclarations.length > 5);
  assert.ok(!text.includes("secret-key"));
});

test("rejects an unexpected model", async () => {
  assert.equal((await handle(post(env.APP_TOKEN, { model: "other" }), env)).status, 400);
});
