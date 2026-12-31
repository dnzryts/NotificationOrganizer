# Notification Organizer

An Android app that records every notification you receive during the day, sorts them into categories, and turns them into a dashboard, a focus score, and practical suggestions for cutting down interruptions.

Everything is stored locally on the phone. Nothing is uploaded.

## Features

**Today**
- Every notification of the day, grouped by category (Messages, Work, Social, Finance, Shopping, Promotions, News, Entertainment, Travel & Delivery, Calendar, System, Other)
- Timeline view and a **Needs action** view (messages, work, finance, calendar and starred items)
- Search, category filters, star items, tick off action items
- Browse previous days

**Tasks & reminders**
- Create a task from any notification (long-press → *Create task*, or tap the 📅 chip)
- Dates and times in notifications are detected automatically ("tomorrow 3pm", "Mon 10:30am", "5 Jan", "15/01", "1530hrs", "in 2 hours")
- Reminders **1 day before** and **1 hour before** (day-only tasks: the morning before and the morning of), with *Mark done* and *Snooze 15 min* buttons
- **Smart filtering**: each notification gets a 0–100 "needs action" score from a future date, action words (appointment, due, meet, review…), requests ("can you…"), the kind of app, and what you've kept or discarded from that app before. Past events, receipts, logins/security alerts and promotions score low. High → added automatically, medium → asks first, low → ignored. Strictness: Strict / Balanced / Relaxed. The task editor shows *Why this task?*
- **Automatic tasks** (default): when a message, email, bank alert or booking mentions a future time, the task is created with its reminders and a notification offers *Undo* / *Edit*. Switch to *Ask first* (one-tap *Add task*) or *Off* in Settings
- Tasks tab grouped into Overdue / Today / Tomorrow / Upcoming / No date / Done; swipe to complete or delete with Undo
- Reminders survive reboots; "Alarms & reminders" permission makes them on-the-minute

**Home-screen widget**
- Long-press your home screen → Widgets → *Notification Organizer*
- Resizes from a 1×1 counter and a one-row strip up to 4×4: Small shows tasks due today with an overdue badge · Wide: Overdue / Today / Next 7 days tiles · Large: adds your next tasks and a **+** button
- Style: 5 themes (Indigo, Ocean, Sunset, Dark, Light) and background opacity from solid to fully clear — in Settings, or the widget's Customize (pencil) button on Android 12+
- Tap a task to edit it; tap the counts to open Tasks. Task titles are hidden while app lock is on

**Gestures**
- Swipe a notification right → mark done (or star), left → delete, with **Undo**
- Long-press a notification → open the app, copy text, star, show only that app, change the app's category, stop recording it
- Swipe the date header left/right to change day
- Tap the summary card's categories or "need your attention" pill to filter

**Dashboard**
- Totals, distraction count, focus score, action items done
- Category donut chart, notifications by hour (peak hour highlighted), top apps, last-7-days trend
- Tap a donut slice, an hour bar or a day to jump to those notifications; tap an app for a detail panel

**Insights**
- **Focus score (0–100)** based on interruptions during your focus hours, the longest quiet stretch, and late-night notifications
- Suggestions such as:
  - mute an app whose notifications are mostly promotions (with a button that opens that app's notification settings)
  - batch a distracting app instead of reacting to every alert
  - your busiest hour, and the absence of a 45-minute quiet block → Do Not Disturb
  - notifications after 10 PM → Bedtime mode
  - day-over-average trends, social-media share, and open action items

**Settings**
- Notification-access status, pause recording
- Focus hours (default 9 AM–6 PM)
- History retention (7 / 14 / 30 / 90 days)
- Per-app category override, or ignore an app entirely
- Delete all data

## How categorization works

`Categorizer.kt` is rule-based and runs on-device:

1. Your per-app override
2. Content rules for mixed apps — e.g. an OTP SMS → Finance, a "12.12 sale" SMS → Promotions, a Shopee "out for delivery" → Travel & Delivery
3. A table of well-known apps (WhatsApp, Slack, Gmail, Grab, Shopee, DBS, OCBC, UOB, …)
4. The category the app itself declares on the notification
5. Keywords in title/text
6. Package-name heuristics (`bank`, `wallet`, `news`, …)

## Install

On your Android phone, download **NotificationOrganizer.apk** from the [Latest build release](https://github.com/dnzryts/NotificationOrganizer/releases/tag/latest) and open it to install (allow installing from unknown sources). Every push to `main` refreshes it.

On first launch, tap **Open settings** and enable **Notification Organizer** under *Notification access*.

> iOS does not allow apps to read other apps' notifications, so this app is Android-only (Android 8.0+).

## Build locally

Requires Android Studio (or JDK 17 + Android SDK 35).

```bash
./gradlew assembleDebug          # app/build/outputs/apk/debug/
./gradlew testDebugUnitTest      # categorizer & insight engine tests
```

## Project layout

```
app/src/main/java/com/notificationorganizer/
├── service/NotificationCaptureService.kt   # NotificationListenerService that captures notifications
├── data/NotificationDatabase.kt            # SQLite storage
├── data/NotificationRepository.kt          # capture pipeline, queries, settings
├── domain/Categorizer.kt                   # rule-based categorization
├── domain/InsightEngine.kt                 # dashboard stats, focus score, suggestions
└── ui/                                     # Jetpack Compose screens (Today, Dashboard, Insights, Settings)
```

## Ideas for next steps

- End-of-day digest notification (WorkManager)
- Weekly report and CSV export
- Home-screen widget with today's count and focus score
- On-device ML categorization learned from your overrides
