export async function onRequestPost({ request, env }) {
  try {
    const body = await request.json();
    const message = String(body.message || body.prompt || body.text || "").trim();
    const agent = String(body.agent || "Personal Assistant").trim();

    if (!message) {
      return Response.json({ error: "Message is required" }, { status: 400 });
    }

    // Keep OPENAI as a backwards-compatible name for the existing Cloudflare secret.
    // The endpoint below is Gemini, so the secret value must be a Google AI Studio API key.
    const apiKey = env.GEMINI_API_KEY || env.OPENAI;
    if (!apiKey) {
      return Response.json(
        { error: "API key missing. Add GEMINI_API_KEY (Google AI Studio key) in Cloudflare Pages secrets." },
        { status: 500 }
      );
    }

    const instructions = {
      "Personal Assistant": "You are BABU NEXA AI, a helpful personal assistant. Reply in the user's language, preferably simple Hindi/Hinglish.",
      "Voice Assistant": "You are BABU NEXA AI voice assistant. Give short, natural replies suitable for being spoken aloud. Reply in the user's language.",
      "Coding Agent": "You are BABU NEXA AI coding agent. Explain and write correct, practical code. Ask for missing requirements only when essential.",
      "Knowledge Agent": "You are BABU NEXA AI knowledge tutor. Explain clearly with examples at the user's level, in their language.",
      "Image Creator": "You are BABU NEXA AI image-creation assistant. Help develop detailed image prompts and explain what image to create. Do not claim an image was generated.",
      "App Builder": "You are BABU NEXA AI app builder. Help plan and build websites and apps with practical code and clear steps."
    };
    const systemInstruction = instructions[agent] || instructions["Personal Assistant"];

    const response = await fetch(
      "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=" + encodeURIComponent(apiKey),
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          systemInstruction: { parts: [{ text: systemInstruction }] },
          contents: [{ role: "user", parts: [{ text: message }] }],
          generationConfig: { temperature: 0.7, maxOutputTokens: 1200 }
        })
      }
    );

    const data = await response.json();
    if (!response.ok) {
      return Response.json(
        { error: data.error?.message || "AI provider request failed" },
        { status: 502 }
      );
    }

    const reply = data.candidates?.[0]?.content?.parts
      ?.map(part => part.text || "")
      .join("")
      .trim() || "Mujhe jawab nahi mil paya.";

    return Response.json({ reply });
  } catch (error) {
    return Response.json({ error: "Server error: " + error.message }, { status: 500 });
  }
}
