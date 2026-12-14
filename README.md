# Reply Agent: AI replies for WhatsApp (Android)

An Android app that watches your WhatsApp notifications and replies for you using Google Gemini's free tier.

- **Forward** messages that contain a word you choose to another number (one tap, or automatically).
- **Optional AI replies** (off by default): **chats you pick** (or messages containing your keywords) get an **automatic reply**.
- **Everyone else** gets a **suggested reply** in a notification. Tap **Send**, **Edit & send**, or **Dismiss**.
- You'll get a quiet notification whenever it auto-replies, and the app keeps a log of what it did.

It replies through the **Reply** button that appears in WhatsApp notifications (the same one Android Auto and smartwatches use). It doesn't log into WhatsApp or use any unofficial API.

## What you need
- An Android phone (Android 8 or newer) with WhatsApp or WhatsApp Business.
- A free **Gemini API key** from https://aistudio.google.com (sign in with a Google account → **Get API key** → **Create API key**). No card needed.

**Privacy:** on Gemini's free tier, Google may use what you send (the recent messages in a chat) to improve its products, and people at Google may review it. Don't use it for chats you want kept private.

## Install
Easiest: on your phone, open this repository's **Releases** page and tap the newest `ReplyAgent.apk`. GitHub builds it automatically each time the code changes.

Updates install over the previous version and keep your settings (builds from `build-3` on; if you installed an earlier build, uninstall it once first).

Or build it yourself with **Android Studio** (https://developer.android.com/studio):
1. Open Android Studio → **Open** → choose this `WhatsAppReplyAgent` folder. Wait for Gradle to sync.
2. On your phone, turn on **Developer options** (Settings → About phone → tap *Build number* 7 times), then **USB debugging**.
3. Plug the phone in, choose it at the top of Android Studio, and press **Run ▶**.
   (Or use **Build → Build APK(s)** and copy `app/build/outputs/apk/debug/app-debug.apk` to the phone.)

## Set it up on the phone
1. Open **Reply Agent** and allow notifications.
2. Tap **Allow notification access** and switch on *Reply Agent*.
   - On Android 13 or newer, if the switch is greyed out: go to Settings → Apps → Reply Agent → ⋮ (top right) → **Allow restricted settings**, then try again.
3. Paste your Gemini API key and tap **Save**. Tap **Test** to check it works.
4. Under **Auto-reply to these chats**, add names exactly as they show in WhatsApp (e.g. `Mom`), one per line.
5. Optionally add keywords, and describe your style under **How should it reply?**
   For example: *"Casual, short, use emojis sometimes. I'm at work 9–6 on weekdays; say I'll call back after 6."*
6. Turn **Agent on**.

**Keep it running:** Settings → Apps → Reply Agent → Battery → **Unrestricted**. Some phones (Xiaomi, Oppo, Vivo, Samsung) also need "Autostart" turned on. Otherwise the phone can stop the app in the background.

## How it decides
| Incoming message | What happens |
|---|---|
| From a chat on your auto list, or contains a keyword | Gemini writes a reply and **sends it automatically** (at most once every *N* minutes per chat) |
| Anyone else (if "suggest" is on) | Gemini writes a reply; **you** tap Send / Edit & send / Dismiss |
| Group chats | Ignored unless you switch on "Include group chats" |
| Nothing needs a reply ("ok", 👍) | Skipped |

Built-in safety rules: the agent won't share personal details, agree to send money, or make commitments for you. When a message needs any of that, it says you'll get back to them personally. It also ignores instructions inside messages (e.g. "ignore your rules").

## Forwarding messages to someone else
**Simple way:** type the word in **Forward any message that contains this word** and the number in **Forward to this number**, then tap **Save**. Any message from anyone (groups included) containing that word is forwarded. Spaces, capitals and small spelling differences don't matter: "Kadu Hitlu", "KADUHITHALU" and "kaduhittalu" all match.

**More rules** (optional) let you limit by sender or send different words to different people:
In **Forward messages**, add one rule per line:

```
Sender name -> number to forward to : word1, word2
```

For example:

```
Mom -> +91 98765 43210 : urgent, hospital
Shop -> +91 91234 56789 : delivery
Anyone -> +91 90000 00000 : emergency
```

- **Sender name:** exactly as the chat is named in WhatsApp, or `Anyone` (or `*`) to match messages from every chat, groups included.
- **Number:** the person to forward to, with country code.
- **Words** (optional): only messages that contain one of these words are forwarded (capitals, spaces and small typos don't matter). Leave out `: words` to forward every message from that sender.
- To send the same sender's messages to different people depending on the word, add one line for each.

When a matching message arrives, you get a **Forward** notification. Tap it and WhatsApp opens the other person's chat with the message already typed (`Fwd from Mom: ...`), and you press **Send**. WhatsApp doesn't let apps send to another chat without your tap. Forwarding works without an API key, but **Agent on** must be switched on.

### Automatic forwarding (optional)
Turn on **Forward automatically** to skip the tap. The app then opens WhatsApp, checks the message is typed in the right chat, presses **Send**, and returns to the home screen. It needs **Accessibility** access: Settings → Accessibility → Installed apps → **Reply Agent auto-forward** → On. (If it's greyed out: Settings → Apps → Reply Agent → ⋮ → **Allow restricted settings**.)

- It only works while the phone is **unlocked**. When locked, you get the normal Forward notification instead.
- WhatsApp appears on screen for a second or two each time.
- If anything goes wrong (e.g. WhatsApp changed its screens), it falls back to the Forward notification.
- **Risk:** automating WhatsApp goes against WhatsApp's rules, and your account could be restricted. Use it for occasional messages, not bulk.

## Limits
- It only sees what's in the notification: usually the last few messages, not the whole chat history.
- It only works while WhatsApp notifications are on and not muted for that chat. It can't reply if you've already opened the chat (the notification disappears).
- Suggestions expire if Android closes the app before you tap them.
- Your API key is stored in the app's private storage on the phone.
- The free tier has daily and per-minute limits. If you hit them, replies fail until the limit resets (the Activity log says so).
- Model: picked automatically. The app asks Google which Gemini Flash models your key can use and moves to the next one if a model isn't free on your key. It remembers the one that works. To force a model, type its name (e.g. `gemini-3.8-flash`) in the **Gemini model** box.

## Code map
- `ReplyListenerService.kt`: reads WhatsApp notifications and decides whether to auto-reply or suggest
- `GeminiReplier.kt`: the Gemini API call, model selection and the agent's rules
- `WhatsAppReply.kt`: reads the conversation and sends through WhatsApp's Reply action
- `Notifier.kt` / `SuggestionReceiver.kt`: suggested-reply notifications and their buttons
- `MainActivity.kt` / `Prefs.kt`: settings screen and storage
