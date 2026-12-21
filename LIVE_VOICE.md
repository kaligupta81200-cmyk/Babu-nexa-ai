# BABU NEXA AI Live Voice

## Current implementation

- Android uses an OkHttp WebSocket to connect to Google's Gemini Live constrained endpoint.
- The backend creates a short-lived, single-use token. The Gemini API key remains on the backend.
- Audio input is mono, signed 16-bit PCM at 16 kHz; audio output is mono, signed 16-bit PCM at 24 kHz.
- The app waits for `setupComplete` before sending microphone frames.
- Server-side voice activity detection and `START_OF_ACTIVITY_INTERRUPTS` are enabled.
- The app enables Android acoustic echo cancellation and noise suppression when the device supports them.
- Saved on-device memory and the selected agent are included in the ephemeral token's constrained setup.

## User controls

- Start Live Voice while the app is open and microphone permission is granted.
- Tap Stop Live Voice to close the WebSocket and release audio resources.
- Live Voice and the background Hey Babu recognizer are mutually exclusive to avoid competing microphone sessions.

## Important limitations

- The current voice path is a beta integration and still requires a real-device session test against the deployed backend and an eligible Gemini API key/quota.
- Aoede is the selected prebuilt voice; perceived voice gender can vary by listener and model output.
- The animated 3D avatar/lip-sync is not implemented by this Live Voice transport.
- The existing App Builder creates source/plans; it does not yet compile arbitrary apps into APKs.
