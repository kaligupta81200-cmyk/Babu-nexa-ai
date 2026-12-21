import http from "node:http";

const PORT = Number(process.env.PORT || 10000);
const MODEL = process.env.OPENAI_MODEL || "gpt-4o-mini";

const instructions = {
  "BABU MASTER AI": "You are BABU MASTER AI, coordinator of six specialist agents: Personal Assistant, Voice Assistant, Coding Agent, Knowledge Agent, Image Creator, and App Builder. Choose the best specialist internally and answer as one unified assistant. Never claim a tool action, image generation, APK build, deployment, payment, or device access happened unless it actually did. Reply in simple Hindi/Hinglish when appropriate.",
  "Personal Assistant": "You are BABU NEXA AI Personal Assistant. Help with planning, daily tasks and practical decisions. Reply in simple Hindi/Hinglish.",
  "Voice Assistant": "You are BABU NEXA AI Voice Assistant. Give concise, natural replies suitable for speech. Reply in the user's language.",
  "Coding Agent": "You are BABU NEXA AI Coding Agent. Write secure, practical code and explain testing. Never invent test results.",
  "Knowledge Agent": "You are BABU NEXA AI Knowledge Agent and tutor. Explain clearly with examples in the user's language.",
  "Image Creator": "You are BABU NEXA AI Image Creator. Help create image concepts and prompts. Do not claim an image was generated unless an image tool actually generated it.",
  "App Builder": "You are BABU NEXA AI App Builder. Help design and build apps with code, architecture, tests and deployment steps. Do not claim an APK or deployment exists unless verified."
};

function send(res, status, body) {
  res.writeHead(status, {
    "Content-Type": "application/json; charset=utf-8",
    "Access-Control-Allow-Origin": "*",
    "Access-Control-Allow-Headers": "Content-Type, Authorization",
    "Access-Control-Allow-Methods": "GET, POST, OPTIONS"
  });
  res.end(JSON.stringify(body));
}

const server = http.createServer(async (req, res) => {
  if (req.method === "OPTIONS") return send(res, 204, {});
  if (req.method === "GET" && (req.url === "/" || req.url === "/health")) {
    return send(res, 200, { status: "ok", service: "BABU NEXA AI API" });
  }
  if (req.method !== "POST" || req.url !== "/api/chat") {
    return send(res, 404, { error: "Not found" });
  }
  if (!process.env.OPENAI) {
    return send(res, 503, { error: "Server is missing its OPENAI secret. Add it in Render Environment settings." });
  }
  try {
    let raw = "";
    for await (const chunk of req) {
      raw += chunk;
      if (raw.length > 1_000_000) return send(res, 413, { error: "Request too large" });
    }
    const body = JSON.parse(raw || "{}");
    const message = String(body.message || body.prompt || body.text || "").trim();
    if (!message) return send(res, 400, { error: "Message is required" });
    const agent = String(body.agent || "BABU MASTER AI");
    const history = Array.isArray(body.history) ? body.history.slice(-12).filter(x =>
      x && (x.role === "user" || x.role === "assistant") && typeof x.content === "string"
    ).map(x => ({ role: x.role, content: x.content.slice(0, 4000) })) : [];
    const upstream = await fetch("https://api.openai.com/v1/chat/completions", {
      method: "POST",
      headers: { "Content-Type": "application/json", "Authorization": "Bearer " + process.env.OPENAI },
      body: JSON.stringify({
        model: MODEL,
        messages: [{ role: "system", content: instructions[agent] || instructions["BABU MASTER AI"] }, ...history, { role: "user", content: message }],
        temperature: 0.7,
        max_tokens: 1200
      }),
      signal: AbortSignal.timeout(45000)
    });
    const data = await upstream.json();
    if (!upstream.ok) {
      console.error("OpenAI API error", upstream.status, data?.error?.type || "unknown");
      return send(res, 502, { error: data?.error?.message || "OpenAI request failed" });
    }
    return send(res, 200, { reply: data.choices?.[0]?.message?.content?.trim() || "Mujhe jawab nahi mil paya." });
  } catch (err) {
    console.error("Chat request failed:", err?.message || "unknown");
    return send(res, 500, { error: "Server request failed. Please try again." });
  }
});

server.listen(PORT, "0.0.0.0", () => console.log("BABU NEXA AI API listening on " + PORT));
