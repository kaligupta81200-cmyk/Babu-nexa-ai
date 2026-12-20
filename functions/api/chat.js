export async function onRequestPost({ request, env }) {
  try {
    const body = await request.json();
    const message = String(body.message || body.prompt || body.text || "").trim();
    const agent = String(body.agent || "Personal Assistant").trim();

    if (!message) {
      return Response.json({ error: "Message is required" }, { status: 400 });
    }

    const apiKey = env.OPENAI;
    if (!apiKey) {
      return Response.json(
        { error: "OPENAI secret missing. Add your OpenAI API key in Cloudflare Pages > Settings > Variables and secrets." },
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
      "https://api.openai.com/v1/chat/completions",
      {
        method: "POST",
        headers: { "Content-Type": "application/json", "Authorization": "Bearer " + apiKey },
        body: JSON.stringify({
          model: "gpt-4o-mini",
          messages: [
            { role: "system", content: systemInstruction },
            { role: "user", content: message }
          ],
          temperature: 0.7,
          max_tokens: 1200
        })
      }
    );

    const data = await response.json();
    if (!response.ok) {
      return Response.json(
        { error: data.error?.message || "OpenAI request failed" },
        { status: 502 }
      );
    }

    const reply = data.choices?.[0]?.message?.content?.trim() || "Mujhe jawab nahi mil paya.";

    return Response.json({ reply });
  } catch (error) {
    return Response.json({ error: "Server error: " + error.message }, { status: 500 });
  }
}
