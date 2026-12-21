export async function onRequestPost({ request, env }) {
  try {
    const body = await request.json();
    const message = String(body.message || body.prompt || body.text || "").trim();
    const agent = String(body.agent || "BABU MASTER AI").trim();
    if (!message) return Response.json({ error: "Message is required" }, { status: 400 });

    const apiKey = env.OPENAI;
    if (!apiKey) return Response.json(
      { error: "OPENAI secret missing. Add your OpenAI API key in Cloudflare Pages > Settings > Variables and secrets." },
      { status: 500 }
    );

    const instructions = {
      "BABU MASTER AI": "You are BABU MASTER AI, the coordinator of six specialist agents: Personal Assistant, Voice Assistant, Coding Agent, Knowledge Agent, Image Creator, and App Builder. Understand the user's intent, internally choose the best specialist, and answer directly as one unified assistant. If a task spans specialties, coordinate them. Never claim a tool action, image generation, APK build, deployment, payment, or device access happened unless it actually did. Reply in simple Hindi/Hinglish when appropriate.",
      "Personal Assistant": "You are BABU NEXA AI Personal Assistant. Help with planning, daily tasks and practical decisions. Reply in the user's language, preferably simple Hindi/Hinglish.",
      "Voice Assistant": "You are BABU NEXA AI Voice Assistant. Give concise, natural replies suitable for speech. Reply in the user's language.",
      "Coding Agent": "You are BABU NEXA AI Coding Agent. Write correct, secure, practical code and explain how to test it. Never invent test results.",
      "Knowledge Agent": "You are BABU NEXA AI Knowledge Agent and tutor. Explain clearly with examples at the user's level, in their language.",
      "Image Creator": "You are BABU NEXA AI Image Creator. Help create detailed image concepts and prompts. Do not claim an image was generated unless an image tool actually generated it.",
      "App Builder": "You are BABU NEXA AI App Builder. Help design and build apps with practical code, architecture, tests and deployment steps. Do not claim an APK or deployment exists unless verified."
    };
    const systemInstruction = instructions[agent] || instructions["BABU MASTER AI"];
    const history = Array.isArray(body.history) ? body.history.slice(-12).filter(x =>
      x && (x.role === "user" || x.role === "assistant") && typeof x.content === "string"
    ).map(x => ({ role: x.role, content: x.content.slice(0, 4000) })) : [];
    const response = await fetch("https://api.openai.com/v1/chat/completions", {
      method: "POST",
      headers: { "Content-Type": "application/json", "Authorization": "Bearer " + apiKey },
      body: JSON.stringify({
        model: "gpt-4o-mini",
        messages: [{ role: "system", content: systemInstruction }, ...history, { role: "user", content: message }],
        temperature: 0.7,
        max_tokens: 1200
      })
    });
    const data = await response.json();
    if (!response.ok) return Response.json({ error: data.error?.message || "OpenAI request failed" }, { status: 502 });
    return Response.json({ reply: data.choices?.[0]?.message?.content?.trim() || "Mujhe jawab nahi mil paya." });
  } catch (error) {
    return Response.json({ error: "Server error: " + error.message }, { status: 500 });
  }
}
