# BABU NEXA AI backend

The Android app uses the Render API endpoint:

`https://babu-nexa-ai-api.onrender.com/api/chat`

The Render web service exposes `GET /health` for health checks and `POST /api/chat` for chat requests. Keep the `OPENAI` API key only in the Render service environment; never put it in the Android APK or source repository.
