# ONYX AI

ONYX AI is an Android AI assistant with a dark purple interface, OpenAI-compatible model connection, attachments, and local chat history.

## Features

- Chat with an OpenAI-compatible API using your own endpoint, model, and API key.
- Attach multiple photos, text files, source files, documents, and ZIP archives.
- Send image attachments to vision-capable models.
- Read text-based files and inspect ZIP archive contents in the conversation.
- Save, reopen, and delete conversations locally on the device.
- Settings for API connection, custom instructions, temperature, appearance, history, and model label.
- Build an installable debug APK with GitHub Actions.

## Build

Push to the repository or run **Build ONYX AI APK** manually in GitHub Actions. Download the `ONYX-AI-build` artifact.

## Connect an AI model

Open **Settings** in the app and enter:
- API base URL, such as `https://api.openai.com/v1`
- Model name (choose a model that supports the features you want, such as image input)
- API key

ONYX sends requests to the OpenAI-compatible `/chat/completions` endpoint. Provider usage may incur charges.

## Attachments

The Android file picker accepts multiple file types. Images are sent as image input, text/code files are included as text, and ZIP files are listed with supported text/code entries extracted. Other binary formats are attached as file metadata; the app does not perform OCR or PDF/document binary extraction yet. Files larger than 8 MB are not embedded.

## Chat storage and security

Chat history and settings are stored in app-private local preferences. Clearing app data removes them. API keys are stored locally and this is not a production-grade secret vault. Do not distribute a build containing a shared API key. For a public release, use an authenticated backend that keeps provider credentials server-side.
