<img src="app/src/main/res/drawable-nodpi/openride.png" width="82" alt="Milo">

# Milo for Android

A voice and text controller for Android 13+ on 64-bit ARM phones. This experimental fork of [Joyride](https://github.com/fundotinc/joyride) runs independently of ChatGPT and Skydive. It offers quick commands, on-device Qwen and OpenRouter. App launches, search and navigation can run several steps from a single request. Sending a WhatsApp message always requires a separate tap.

**Status** • 0.3.0 debug prototype. Physical-device tests are pending. Start with a calculator or another app without private data. The original Joyride code remains on the fork's main branch.

## First run

1. Install a build you trust. Open **Milo** and choose **Enable Android controls**. The service is called **Milo controls**. If Android blocks it, keep your device protections enabled.
2. Select **Quick commands** and tap **Start Milo**. Open Calculator manually.
3. Tap the floating **Milo** button. Type **Go home** or use **Speak on device**. Review the command and then tap **Run this step**. Check the target app before approving.
4. Hold **Milo** to swap sides. **Cancel** dismisses a step. **Stop session** ends control. Screen off and the ten-minute timeout end the session too. To revoke the service's Android access, switch it off in Accessibility.

Speech needs Android's on-device recogniser and an installed language pack. The microphone is requested on first use. If your phone lacks offline recognition, use the keyboard.

## Hey Milo

1. On the main screen tap **Teach my voice**. Allow the microphone and notifications. Tap **Record** for each of three examples of “Hey Milo”. Leave a short pause after each one.
2. Select **Listen during this session** and tap **Start Milo**. While the floating button shows **Milo •**, say **Hey Milo** by itself. Wait for the beep or the listening panel, then say **Open Calculator**. Speech availability depends on the phone and its offline language pack.
3. Use **Mute** in the notification to end wake listening while keeping typed controls. **Stop session** ends both. Wake listening pauses during tasks and reviews. Turn it back on by starting a new session. **Delete my voice profile** removes the stored patterns when the session is off.

The detector compares short sound patterns to your three examples locally. It keeps derived voice features in app-private storage outside backups. The phrase is learned acoustically and can match similar sounds or other people. It does not authenticate you. Audio for a command goes to Android's on-device recogniser. No microphone audio goes to OpenRouter. A foreground microphone notification stays visible during wake mode. Screen off or ten minutes ends the session. No automatic start at boot or from a locked screen.

**Add Quick Settings tile** and **Add home screen widget** request launcher shortcuts. Each starts Quick commands with the wake word off or stops the current session. They require support from the device launcher.

See the [capability comparison with Joyride](CAPABILITIES.md) and [test scope](TESTING.md).

## Ask once

- **Open Spotify** looks up Android launcher activities in the current profile, including apps on other pages. A unique exact match launches directly. For ambiguous names choose from the list. If no match is available, Milo can try accessible home pages and ask you to confirm a shortcut.
- **Open WhatsApp, go to Dad and send a message saying I am on my way** searches for an exact name. If the text is missing, Milo asks for it. It tries search, scrolls in both directions and can try the contact picker. It reads the chat title and draft again when you tap **Send to Dad**. Verify who is in the chat yourself. A display name is not a unique identifier. Cancel can leave a draft behind.
- **Open app drawer** uses the current launcher's all-apps action when available.
- **Swipe left**, **Point to Search**, **Drag Music to Games**, **Cursor left** and **Backspace** require a separate review. Gestures use the current app window. Drag needs two distinct labelled targets. Cursor controls require a focused text field with no selection.
- **Find Downloads in Files** looks for a matching labelled result and lets you approve the tap. Only use non-sensitive queries. Search text may reach the app's own servers.

These English shortcuts work in all modes. The app needs Android to expose the correct labels, scroll actions and WhatsApp view IDs. The controls can stop on timeouts, repeated screens, ambiguous names or unsupported layouts. They do not solve arbitrary tasks. By default the microphone is off. Start dictation explicitly or enable the optional wake word for one session.

## Royal Kingdom experiment

Requires Android 14+ with the game open in portrait. Use **Milo** in the game. The game window is sampled locally. No game pictures are saved or sent to a model. Observation and gestures end on cancellation, window changes, a four-minute command limit or session expiry.

1. Say **Watch my screen** on an open board. Play at a normal pace, pausing to let tiles settle. Tap **Done** when finished. Two matching observations are required. The count goes up only when a board change strongly suggests one swap.
2. Open the next board yourself in the same session. **Suggest a move** displays one direction with row and column counted from the upper left. A local solver checks lines and squares, favouring observed colours, direction and board region among similar moves. These counts expire when the session ends. It cannot learn a whole game or replay touch events.
3. **Play the next round** shows a separate warning. [Dream Games prohibits bots](https://www.dreamgames.com/en/terms) and [penalties include lost items and tournament bans](https://dreamgames.helpshift.com/hc/en/6-royal-kingdom-1676903479/faq/133-cheating/). Avoid automated play on your account. If explicitly approved, this attempts up to 36 ordinary adjacent swaps on the current recognised gold-framed grid, rechecking after each move. Use **Stop** to cancel further moves. A gesture already dispatched may finish.

The reader recognises four ordinary colours and skips uncertain cells. Limited observation and hints are also available on the outer sections of a split nine-column board. The partial reader cannot trigger gestures. Blockers, goals, cascades, power-ups, remaining turns and special levels are not understood. Detection may fail or make mistakes. There are no menu, purchase, booster-button or level-start actions in this mode.

## Choosing a mode

| Mode | What it does | Setup |
| --- | --- | --- |
| Quick commands | Exact English instructions in all three modes | No model, key or internet needed |
| Qwen | Matches less literal requests to a short list of controls on the phone | Import the verified model once |
| OpenRouter | Shows the outgoing request for approval and asks a free model to select a control | Enter your own [key](https://openrouter.ai/settings/keys) each session |

Try **Open Calculator**, **Tap Search**, **Scroll down**, **Go back**, or **Type hello** in an already focused, empty text field. App and button names must match what Android exposes. For an AI example, open an app with a labelled Search button and ask **I want to find something**. The choices depend on what the app exposes to Accessibility. Some apps, games and custom-drawn screens expose very little.

The AI sees a list of actions, with at most 18 entries. It cannot see pixels, run arbitrary commands, type generated text or perform an unattended sequence. Scroll works on the first accessible scroll container. The app may refuse ambiguous labels, changed screens, settings or password fields. English keyword filters are incomplete. Keep sensitive content, money and authentication out of commands.

### Local model

Choose **Qwen**, download [Qwen2.5 0.5B Instruct Q4_0](https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/blob/9217f5db79a29953eb74d5343926648285ec7e67/qwen2.5-0.5b-instruct-q4_0.gguf) and select **Import downloaded GGUF**. The app copies the file to private storage after checking its size and SHA-256. Allow about 860 MB for both copies. Delete the original download after successful import if needed.

- File size is 428,730,208 bytes. Runtime memory use is higher.
- SHA-256 is `7671c0c304e6ce5a7fc577bcb12aba01e2c155cc2efd29b2213c95b18edaf6ed`.
- CPU only, three threads, 1,024-token context. The model is released after each query to limit retained memory. This adds latency. No automatic cloud fallback.
- The weights are separate from the APK. The app accepts only the linked version.

On a Linux CPU with llama.cpp b9878, the raw model selected 5 of 8 expected actions with the action-name prompt. It confused the main screen with Search, scrolled in the wrong direction, and suggested Search for an unsupported shopping request. The application adds explicit shortcuts and filters before inference. See [the test notes](TESTING.md). Speed and accuracy on a particular phone remain unverified.

### Cloud privacy

OpenRouter uses `openrouter/free`, which may switch between providers, rate limit, or return no result. The request asks providers to deny data collection. Check the provider's terms before use. There is no paid fallback. Screen labels can include names and message snippets. Inspect the preview and cancel if private details are present. No screenshots or audio are sent by Milo to OpenRouter. Android's recogniser and your keyboard are separate components.

The key stays in process memory. It is sent in the authorization header only to OpenRouter. Cancelling discards the pending answer and cannot retract a request already sent. A stopped session does not disable the system Accessibility permission.

## Build from this branch

Use JDK 21 and an Android SDK with platform 35 and the build tools requested by the Android Gradle plugin. Set ANDROID_HOME and JAVA_HOME, then run from the repository root.

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

On Windows use `gradlew.bat :app:testDebugUnitTest :app:assembleDebug`. The output is `app/build/outputs/apk/debug/app-debug.apk`. Keep the signing key private. A build signed by a different key requires uninstalling the previous copy, which removes its private model.

For a Java-only build without the ARM64 Qwen library, use `./gradlew -Pportable=true :app:testDebugUnitTest :app:assembleDebug`. Its APK goes to `app/build/portable/outputs/apk/debug/app-debug.apk`. This build is intended for other Android 13+ architectures, including 32-bit ARM. It retains Quick commands, OpenRouter and local wake detection. Both builds use the same Android application ID as OpenRide. Signing certificates must match for in-place updates.

## Credits

Milo is an independent derivative of Thomas Dimson and contributors' MIT-licensed Joyride, based on revision a4afc71. The app and execution loop were rebuilt for labelled actions. The build retains the Gradle wrapper and adapts Joyride's Android accessibility and sensitive-field checks. See [LICENSE](LICENSE) and [bundled notices](app/src/main/assets/NOTICES.txt). Local inference uses [llama-android 0.1.1](https://github.com/ffmpegkit-maintained/llama-android) and llama.cpp. No affiliation with the original maintainers or model providers.
