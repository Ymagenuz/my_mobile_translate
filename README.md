# SnipDo Translate for Android

**English** | [简体中文](README.zh-CN.md)

The Android counterpart of [SnipDo Translate](https://github.com/Ymagenuz/my_snipdo_translate) for Windows: translation, dictionary lookup and OCR through your own OpenAI-compatible API key, with the same prompts, providers and behaviour. It needs Android 8.0 or later, on-screen selection included.

## Ways to translate

- **Select text in any app**, then choose **SnipDo Translate** from the selection menu. The result opens in a sheet over that app.
- **Share** text or an image to the app.
- **Translate clipboard** tile in Quick Settings: translates what you've just copied, or opens a box to type in when there's nothing new to translate. **New text** on the result brings the box back for the next word.
- **Select on screen** tile, or the optional accessibility shortcut: pick words directly from whatever is on the screen.
- **Camera** and **Photo** in the app, using the same pens as on-screen selection.
- Or type in the app. Short terms are looked up in the dictionary automatically.
- **Interpret** in the app: a conversation between people who speak different languages, translated sentence by sentence.

## Selecting on the screen

Pull down the shade and tap **Select on screen**. Android asks whether to share the screen with SnipDo; tap **Start** or **Share screen**. If you turned on the optional accessibility service (below), it doesn't ask, and the service's shortcut works too. SnipDo takes one screenshot and stops capturing, and the screen then looks frozen, apart from a floating toolbar. The text is scanned on the phone, and nothing is shown or sent until you act. You can also take a screenshot as usual and share it to SnipDo, which opens it with the same pens.

| Tool | What it does |
|---|---|
| Text pen | Tap toggles a word. Drag selects every word in between, in reading order. |
| Plus pen | Adds every word the stroke touches, whatever the reading order. Tap it again to change its width. |
| Minus pen | Removes every word the stroke touches. It has its own width. |
| Lasso | Circle a region to add the words inside it. |
| Paragraph pen | Tap toggles a whole paragraph. |
| Area pen | Drag a rectangle to have the vision model read just that region, for what the scan can't read: Russian, handwriting, stylised text. |

The toolbar also has undo and redo, select all, clear, a reading-order or selection-order toggle, and the scan language (中, A, あ, 한). Drag it by the bar along its top or the gaps in its rows; it snaps to the nearest side, remembers its place and collapses to a pill. Two fingers pinch and pan the frozen image. Confirm with **Translate**, which shows how many words are selected, or **Copy**, or tap **Edit** to correct what the scan misread before anything is sent. After a translation, **Edit** in the result does the same and translates again. Once something is translated, swiping the result down, tapping outside it or Back returns to the live app; **Select again** goes back to your selection to change it. ✕ on the toolbar also returns to the app.

Translate also sends the picture the words are on, so the model can take the page into account: what it's about, what a word means there, who "it" is, and what the scan misread. That's the whole photo or screenshot, without the status and navigation bars if SnipDo captured it. Only the words you chose are translated. It needs a model that reads images, with **Supports image input** on in **Settings → Translation service**. If the model turns the picture down, the words are translated on their own. Back-translation never gets the picture, so it stays a check on the wording. To send only the words, turn off **Settings → Translation → Use the page as context**.

Translations fade in as they stream, as on the desktop, and a thin teal line sweeps to and fro until the translation is complete, so you can tell that more is coming however far you've scrolled. It runs along the bar under a result, and at the top of the app's page. With Android's **Remove animations** setting on, text appears at once and the line stands still.

Links in a result are blue and underlined; tap one to open it in your browser or mail app. Only web and email links open, so a link to a file or another app never does anything.

### Setup

Add the **Select on screen** tile to Quick Settings, from **Settings → Screen selection** in the app or by editing Quick Settings. New tiles usually go on the last page; tap the pencil (Edit) button in Quick Settings to move it.

That's all. Screen selection uses Android's standard screen-capture permission, so there is nothing to turn on, it works the same on every phone, and clearing SnipDo from recent apps doesn't stop it. Android asks every time, and briefly shows its screen-sharing indicator while SnipDo takes the screenshot.

### Optional: the accessibility service

On Android 12 and later, screen selection can also run as an accessibility service, as it did in version 0.1. While it's on, the tile captures straight away without Android asking, and the frozen screen opens as an overlay over everything. Its shortcut, a floating button or gesture, starts a selection from any screen without opening Quick Settings.

1. In the app: **Settings → Screen selection → Accessibility settings**, and turn on **SnipDo screen selection**.
2. Android blocks this for apps installed from outside a store. If it says the setting is restricted, open **App info**, tap the **⋮** menu, choose **Allow restricted settings**, and try step 1 again. The menu varies by phone maker.
3. Optional: on the same accessibility page, turn on the **SnipDo screen selection shortcut**.

Whenever the service isn't running, the tile falls back to the screen-capture permission above, so it always works. Some phones turn the service off: Xiaomi's HyperOS does when SnipDo is cleared from recent apps. **Settings → Screen selection** shows whether it's on.

The overlay works like the screen-capture way: part of a result can be selected, with a menu of its own for **Copy** and **Select all**, since Android's text toolbar doesn't open over the overlay; **Edit** gets **Cut** and **Paste** too. Messages such as **Copied** show inside it, and the status and navigation bars aren't scanned, so **Select all** doesn't pick up the clock. The overlay covers the system bars with their frozen picture, so with three-button navigation use ✕ or swipe the result away to leave.

When text runs past the bottom of the screen, the overlay can carry on below it. Once your selection reaches the bottom, **Continue below** appears at the bottom edge. It keeps the words and leaves the frozen screen, with a small bar in its place. What you kept stays marked on the live app, in a colour of its own apart from the selection's blue: in apps that tell accessibility services how far they scroll, the mark moves with the text as you scroll, and elsewhere it fades once you touch the screen. Scroll the app as usual, then tap **Capture** in the bar, the tile or the shortcut. On the new screen, the lines you already have keep that colour and can't be selected twice, so you can see where you stopped and select from there. Where the scan doesn't find their text again, the place the scrolling took them still shows them. If the last line was cut off by the edge, its whole version on the new screen starts out selected in its place. **Translate**, **Edit** and **Copy** then use every part as one text, with a paragraph that runs across screens joined up; the picture that goes along for context is of the last screen. The bar's **Translate** translates what you have without capturing again, with no picture, and its ✕ discards it. Only the words are kept between screens, never the screenshots.

## Choosing who serves an OpenRouter model

OpenRouter passes each request on to one of the providers that run the model, and their prices, speed and handling of your text differ. With OpenRouter chosen, **Settings → Translation service** shows, as on the desktop:

- **The model's details:** when it was released, whether it reads images and thinks, and about what 1,000 word lookups and 1,000 short passages cost. The estimates use what DeepSeek V4.1 Flash 1214 averaged in the desktop app's own tests, without a picture; other models differ a little, and a picture sent for context adds to the cost.
- **Served by:** **Recommended providers**, **My own list** or **Automatic**, where OpenRouter chooses each time. The recommended ones, for `deepseek/deepseek-v4.1-flash-1214`, are Morph, then Particle AI, then DeepInfra.
- **Tried in order:** your providers, first choice on top, with arrows to move them and ✕ to remove one. **If all of these are down, use any other provider** decides whether anyone else may step in; with it off, the request stops with an error instead.
- **Choose providers:** all of the model's providers with their prices and, with an API key, their speed over the last half hour. Tick as many as you like. *Low precision* marks providers that run a model compressed to 6 bits or fewer, which can cost quality.
- **Only providers that don't keep your text:** limits the choice, your list and any provider that steps in to those OpenRouter lists as keeping no data (zero data retention).

The choice belongs to the model: another model starts with its own, and going back brings the earlier one back while the page is open. Choosing another model also sets **Supports image input** and **Turn off thinking** from its details; you can still change both. Only providers' standard prices are used, never faster tiers that cost several times as much. **Save** applies it all; leaving the page with unsaved changes asks first.

## Interpretation

Tap **Interpret** in the app. At the bottom there's a button for each speaker, **Speaker A** and **Speaker B** to begin with, and each speaker's language above their button. A starts in the phone's language and B in English, or Chinese if the phone is in English.

- **Tap** a speaker's button and talk; it listens until you tap it again. After a minute without speech it stops by itself.
- Or **press and hold** it while you talk, and let go when you're done.
- While the microphone is open, the button shows its level as a moving wave, so you can see you're being heard. With Android's **Remove animations** setting on, the button says **Listening** instead.
- **+** adds a speaker, up to six (A to F). Tap a speaker's language to change it. While there are more than two speakers, ✕ next to the language removes that speaker.

Each sentence is translated as soon as it's heard, while listening carries on, into the languages of all the other speakers. With **Read aloud** on, the translations are spoken between sentences: listening pauses meanwhile so the phone doesn't hear itself, and someone holding their button is never interrupted. 🔊 reads one again. Pressing another speaker's button stops the reading. The screen stays on while the page is open, and listening stops when you leave it.

The microphone permission is asked for the first time a button is pressed. The speech is turned into text by the phone's speech recognition service, such as Google's or Xiaomi's, and read aloud by its text-to-speech, so both need to be on the phone; if there's no recognition service, the page says so. Xiaomi's engine records under its own name, so it needs the microphone permission itself: if it doesn't have it, the page names it and links to its App info.

Not every engine hears every language. Xiaomi's hears only Chinese and English, for example. A language the phone can't hear is marked in the language menu, and its speaker's button is dimmed: pressing it explains instead of listening. That speaker can't talk, but still gets translations into their language, read aloud if the phone has a voice for it.

If your model accepts audio, the model can hear those languages instead, much as it reads images for OCR. Turn on **Supports audio input** for your provider in **Settings → Translation service**. SnipDo then records those speakers itself, splits what they say into sentences at the pauses, and has the model write down each sentence before translating it. Recording carries on meanwhile, so the speaker can keep talking. The language menu marks these languages **Heard through your model**. With the switch on, a phone without any speech recognition hears everyone this way. It's off by default, because most text models don't accept audio, including OpenAI's GPT-5 models and DeepSeek's. Audio-capable ones include Gemini Flash models on OpenRouter and OpenAI's gpt-audio models, and the model you choose also does the translating.

The text is translated through your API key with the translation model. The conversation stays on the page until you clear it or close the app, and isn't saved to history.

## Privacy

- Screen selection captures only after you tap the tile and allow it in Android's dialog. It takes a single screenshot and stops straight away.
- The optional accessibility service can only take a screenshot, and only when you tap the tile, its shortcut or **Capture** while continuing a selection. It's configured so it can't read other apps' content. While you continue a selection, it also notices how far the app scrolls, to keep your selection marked.
- Screenshots stay in memory and are never written to storage or history. The scan runs on the phone.
- Nothing is sent until you confirm. With **Use the page as context** on, as it is to begin with, translating words you selected sends the whole screenshot or photo to your API provider along with them. Turn it off to send only the words, for instance if what's around them is private.
- The area pen sends the rectangle you draw, and **Read with AI** the whole image, to have the text read. The translation that follows takes the page along in the same way.
- Interpretation only listens while a speaker's button is on. The phone's speech recognition service hears the audio, and may send it to its maker's servers, as Google's does; SnipDo itself sends only the recognised text, with the last few lines for context, to your API provider. With **Supports audio input** on, speakers whose language the phone can't hear are recorded by SnipDo instead, and each sentence goes to your API provider as audio. Recordings stay in memory until they're sent and aren't kept. Conversations aren't saved.
- The **Translate clipboard** tile sends each text you copy once, when you tap it. Text its app marked as sensitive, as password managers do, is never sent unless you paste it yourself.
- With OpenRouter chosen, opening **Settings → Translation service** asks OpenRouter for the model's details and providers. That sends the model ID and your OpenRouter key, if there is one, but never any text.
- API keys are encrypted with a key held in the Android Keystore. Backups and device transfers are turned off.
- ML Kit's own usage logging is disabled in the app: with its upload path removed, logged events are discarded on the phone.
- Update checks ask GitHub for the latest release and reveal only the app version. **Update now** downloads the APK only from this project's GitHub release, checks it against the release's SHA-256 file and that it carries the same signature, then Android asks you to confirm installing it. The first time, Android also asks you to let SnipDo install apps.

## Differences from the desktop app

- Words selected on a screenshot or photo are translated with the page as context. The desktop app reads the text from an image and translates only that text.
- Custom providers must use HTTPS, because plain HTTP would send API keys across shared networks.
- OpenRouter's preset model is still `openai/gpt-5.6-luna`, and a new installation starts on GPTSAPI; the desktop app starts on OpenRouter with `deepseek/deepseek-v4.1-flash-1214`.
- Not included yet: LaTeX typesetting (formulas are protected during translation and shown as source), **Locate in translation**, and Markdown formatting in the input box.
- Russian isn't supported by the on-device scan; use the area pen.

## Building

The toolchain lives in `D:\Android` and is used per command, with no system changes: JDK 21 in `jdk-21`, the SDK in `Sdk`, Gradle's cache in `gradle-home`. Set `SNIPDO_ANDROID_ROOT` to use another location.

```powershell
.\scripts\gradle.ps1 testDebugUnitTest          # tests on the PC
.\scripts\gradle.ps1 connectedDebugAndroidTest  # tests on a device or emulator
.\scripts\gradle.ps1 assembleDebug              # debug APK
.\scripts\gradle.ps1 assembleQa                 # optimised code, installable on an emulator
.\scripts\test_summary.ps1                      # how many tests really ran
```

Always check the `qa` build before a release. Release builds shrink code, which can break things that work in debug: ML Kit crashed this way until `app/proguard-rules.pro` kept what it needs.

`scripts/generate_golden.py` records the desktop app's prompts and text rules, which the tests compare against. Run it again if those change on the desktop. `scripts/mock_llm.py` is a local stand-in API for end-to-end checks without a real key. With `MOCK_LOG` set to a file, it logs the text it's sent and keeps the last picture next to it; its model `mock-text-only` turns pictures down. On an emulator without a microphone or speech service, start `.debug.InterpretFixtureActivity` in a fresh process to open the interpretation page with scripted speech; read-aloud text goes to logcat under `InterpretFixture`. The extra `phone_languages` (such as `zh,en`) makes it hear only those, as Xiaomi's engine does, and `synthetic_audio` gives the model's recording a voice-like tone, so with **Supports audio input** on the other languages go through the model and `mock_llm.py` end to end.

## Signing

Release APKs are signed with `D:\Android\keys\snipdo-release.jks`; its passwords are in the git-ignored `keystore.properties`. **Back up both files somewhere safe.** If they're lost, future APKs can't update installed copies.

## Publishing a release

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`, and add an entry to both changelogs.
2. Run `.\scripts\build_release.ps1`.
3. Create a full GitHub release tagged `v<version>` with `dist\SnipDoTranslate.apk` and `dist\SnipDoTranslate.apk.sha256`.

Apps check this project's latest release at most once every 6 hours and show ⬇ next to **Settings** when a newer one is available.
