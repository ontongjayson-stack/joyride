<img src="app/src/main/res/drawable-nodpi/openride.png" width="82" alt="OpenRide">

# OpenRide for Android

A voice and text controller for Android 13+ on 64-bit ARM phones. This experimental fork of [Joyride](https://github.com/fundotinc/joyride) runs independently of ChatGPT and Skydive. It offers quick commands, on-device Qwen and OpenRouter. Each command proposes one action for you to approve.

**Status** • 0.1.0 prototype. Physical-device tests are pending. Start with a calculator or another app without private data. The original Joyride code remains on the fork's main branch.

## First run

1. Install a build you trust. Open **OpenRide** and choose **Enable Android controls**. The service is called **OpenRide controls**. If Android blocks it, keep your device protections enabled.
2. Select **Quick commands** and tap **Start OpenRide**. Open Calculator manually.
3. Tap the floating **Ride** button. Type **Go home** or use **Speak on device**. Review the command and then tap **Run this step**. Check the target app before approving.
4. Hold **Ride** to swap sides. **Cancel** dismisses a step. **Stop session** ends control. Screen off and the ten-minute timeout end the session too. To revoke the service's Android access, switch it off in Accessibility.

Speech needs Android's on-device recogniser and an installed language pack. The microphone is requested on first use. If your phone lacks offline recognition, use the keyboard.

## Choosing a mode

| Mode | What it does | Setup |
| --- | --- | --- |
| Quick commands | Exact English instructions in all three modes | No model, key or internet needed |
| Qwen | Matches less literal requests to a short list of controls on the phone | Import the verified model once |
| OpenRouter | Shows the outgoing request for approval and asks a free model to select a control | Enter your own [key](https://openrouter.ai/settings/keys) each session |

Try **Open Calculator**, **Tap Search**, **Scroll down**, **Go back**, or **Type hello** in an already focused, empty text field. App and button names must match what Android exposes. For an AI example, open an app with a labelled Search button and ask **I want to find something**. The choices depend on what the app exposes to Accessibility. Some apps, games and custom-drawn screens expose very little.

The AI sees a list of actions, with at most 18 entries. It cannot see pixels, run arbitrary commands, type generated text or perform an unattended sequence. Scroll works on the first accessible scroll container. The app may refuse ambiguous labels, changed screens, settings or password fields. English keyword filters are incomplete. Never use it for money, authentication, private messages or consequential actions.

### Local model

Choose **Qwen**, download [Qwen2.5 0.5B Instruct Q4_0](https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/blob/9217f5db79a29953eb74d5343926648285ec7e67/qwen2.5-0.5b-instruct-q4_0.gguf) and select **Import downloaded GGUF**. The app copies the file to private storage after checking its size and SHA-256. Allow about 860 MB for both copies. Delete the original download after successful import if needed.

- File size is 428,730,208 bytes. Runtime memory use is higher.
- SHA-256 is `7671c0c304e6ce5a7fc577bcb12aba01e2c155cc2efd29b2213c95b18edaf6ed`.
- CPU only, three threads, 1,024-token context. The model is released after each query to limit retained memory. This adds latency. No automatic cloud fallback.
- The weights are separate from the APK. The app accepts only the linked version.

On a Linux CPU with llama.cpp b9878, the raw model selected 5 of 8 expected actions with the action-name prompt. It confused the main screen with Search, scrolled in the wrong direction, and suggested Search for an unsupported shopping request. The application adds explicit shortcuts and filters before inference. See [the test notes](TESTING.md). Speed and accuracy on a particular phone remain unverified.

### Cloud privacy

OpenRouter uses `openrouter/free`, which may switch between providers, rate limit, or return no result. The request asks providers to deny data collection. Check the provider's terms before use. There is no paid fallback. Screen labels can include names and message snippets. Inspect the preview and cancel if private details are present. No screenshots or audio are sent by OpenRide to OpenRouter. Android's recogniser and your keyboard are separate components.

The key stays in process memory. It is sent in the authorization header only to OpenRouter. Cancelling discards the pending answer and cannot retract a request already sent. A stopped session does not disable the system Accessibility permission.

## Build from this branch

Use JDK 21 and an Android SDK with platform 35 and the build tools requested by the Android Gradle plugin. Set ANDROID_HOME and JAVA_HOME, then run from the repository root.

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

On Windows use `gradlew.bat :app:testDebugUnitTest :app:assembleDebug`. The output is `app/build/outputs/apk/debug/app-debug.apk`. Keep the signing key private. A build signed by a different key requires uninstalling the previous copy, which removes its private model.

## Credits

OpenRide is an independent derivative of Thomas Dimson and contributors' MIT-licensed Joyride, based on revision a4afc71. The app and execution loop were rebuilt for labelled actions. The build retains the Gradle wrapper and adapts Joyride's Android accessibility and sensitive-field checks. See [LICENSE](LICENSE) and [bundled notices](app/src/main/assets/NOTICES.txt). Local inference uses [llama-android 0.1.1](https://github.com/ffmpegkit-maintained/llama-android) and llama.cpp. No affiliation with the original maintainers or model providers.
