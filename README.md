# ONYX AI

ONYX AI is an Android coding-assistant starter app with a dark purple interface and an OpenAI-compatible chat connection.

## Build

Open this repository in Android Studio, or push a commit to run **Build ONYX AI APK** in GitHub Actions. The workflow uploads an artifact named `ONYX-AI-build`.

## Connect an AI model

Open Settings in the app and enter:
- API base URL (for example, `https://api.openai.com/v1`)
- Model name
- API key

The app sends chat requests to the OpenAI-compatible `/chat/completions` endpoint. API usage may incur charges from your provider.

## Security note

This starter stores the entered API key in app-private preferences, which is not a production-grade secret vault. Do not distribute a build containing a shared API key. For a public release, route requests through a backend that keeps provider credentials server-side and add proper authentication.

## Current scope

This first build provides the branded chat UI and live model connection. Project file management, GitHub operations, code execution, voice, and image generation are not implemented yet.
