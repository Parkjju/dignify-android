# Play 출시 노트

업로드할 때 Play Console에 붙여 넣는 "이 버전의 새로운 기능"이다. **앱 안의 What's New
(`Changelog.kt`)와 다른 글이다** — 이쪽은 스토어에서 업데이트 목록을 훑는 사람이 읽고,
저쪽은 이미 업데이트를 받은 사람이 읽는다. 그래서 여기엔 버그 수정도 한 줄 들어간다.

- 언어는 **한국어(대한민국)만** 낸다(`../../marketing/play/listing.md`와 같은 판단 — 주력 시장이
  한국이고 앱 화면이 한국어다). EN은 나중에 쓸 수 있게 같이 적어 둔다.
- 한 언어당 **500자**가 상한이다.
- 기준은 **직전에 Play에 올라간 빌드**지 직전 커밋이 아니다. 하입 따라가기 피드는
  `versionCode 8`로 이미 나갔으므로 새 소식이 아니다 — 1.1.0은 그 사실에 이름과 앱 안 노트만
  붙인 릴리즈였고 Play에는 올라가지 않았다.

---

## 1.4.0 (versionCode 20)

기준: `versionCode 17` (1.3.2). 앞 세 줄은 앱 안 노트(`whatsnew_140_*`)와 같은 내용이고, 나머지 줄은 스토어에만 쓴다
(앱 안 네 번째 줄은 길게 누르기 메뉴 안내다).

### KO

```
• Picks 화면이 새로워졌어요. 위에는 내 취향과 겹치는 픽, 아래에는 새로 올라온 픽이 보여요.
• 픽을 누르면 곡 목록부터 보여 드려요. 한 번에 재생하거나, 곡을 눌러 자세히 볼 수 있어요.
• 픽을 만들 때 한 줄 소개를 쓰고, 곡 순서를 바꾸고, 내 사진을 커버로 쓸 수 있어요.
• 올린 픽도 수정할 수 있어요. 제목, 소개, 커버, 곡 순서를 바꿔 보세요.
• 픽을 공유하면 링크도 같이 가요. 링크를 누르면 앱에서 그 픽이 바로 열려요.
• 작은 화면이나 큰 글꼴에서 글자가 잘리고 화면이 깨지던 문제를 고쳤어요.
```

### EN (보류 — 등록정보가 KO만이라 지금은 안 올린다)

```
• Picks has a new look: picks that match your taste up top, the newest ones below.
• Tap a pick to see its tracks first, then play it all or tap a track for details.
• When you make a pick, add a one-line intro, reorder tracks, and use your own photo as the cover.
• You can edit a pick after posting: title, intro, cover, and track order.
• Shared picks now come with a link that opens the pick right in the app.
• Fixed cut-off text and broken layouts on small screens and with large fonts.
```

---

## 1.3.0 (versionCode 14)

기준: `versionCode 13` (1.2.1, 마지막으로 Play에 올라간 빌드). feed_coachmark 1.0~1.2까지만 들어간다 —
1.3(곡 고르기 트레이)은 1.3.1이다.

앞 세 줄은 앱 안 노트(`whatsnew_130_*`)와 같은 내용이다. 마지막 줄은 새로 설치한 사람만 겪는
변화(튜토리얼 카드 → 피드 제스처 코치마크)라 앱 안 노트에는 없고 스토어에만 쓴다.

### KO

```
• 하입이 좋아요로 바뀌었어요. 하트를 누르거나 곡을 두 번 탭하면 저장돼요.
• 좋아요를 누르면 커버 위에 큰 하트가 떠요.
• 곡 상세는 이제 아트워크 아래 ••• 버튼에서 볼 수 있어요.
• 처음 시작할 때 설명 카드 대신 피드에서 직접 따라 하며 사용법을 익혀요.
```

### EN (보류 — 등록정보가 KO만이라 지금은 안 올린다)

```
• Hype is now Like. Tap the heart or double-tap a track to save it.
• Like a track and a big heart pops up on the cover.
• Track details moved to the ••• button under the artwork.
• New here? Learn the feed by trying the gestures yourself instead of reading cards.
```

---

## 1.2.1 (versionCode 13)

기준: `versionCode 12` (1.2.0, 마지막으로 Play에 올라간 빌드).

버그 수정 하나짜리 릴리즈다. 앱 안 노트(`Changelog.kt`)는 **안 붙인다** — 런북 §2대로
버그 수정만이면 새 소식 화면을 띄울 게 없다. 이번엔 유저가 실제로 겪은 문제(온보딩 안내의
"다음"이 실기기에서 안 눌림)라 스토어 노트엔 한 줄 적는다.

### KO

```
• 처음 사용 안내에서 "다음" 버튼이 눌리지 않던 문제를 고쳤어요.
```

### EN (보류 — 등록정보가 KO만이라 지금은 안 올린다)

```
• Fixed the "Next" button not responding in the first-run guide.
```

---

## 1.2.0 (versionCode 12)

기준: `versionCode 11` (1.1.2, 마지막으로 Play에 올라간 빌드). 그 사이 코드 변경은 이 릴리즈
하나뿐이라 기준과 내용이 처음으로 딱 떨어진다.

기능 하나짜리 릴리즈다. 앱 안 노트(`Changelog.kt`의 `whatsnew_120_*`)와 **같은 기능을 다르게
쓴 글이다** — 저쪽은 이미 받은 사람에게 "무엇이 바뀌었는지"만 알리면 되지만, 이쪽은 스토어에서
업데이트 목록을 훑는 사람이라 "그래서 뭐가 좋아지는지"까지 말해야 한다.

버그 수정 줄은 없다. 이번에 고친 건 하입 실패 로그처럼 유저에게 안 보이던 것뿐이라,
"고쳤어요"라고 쓰면 겪은 적 없는 문제를 있었다고 말하는 셈이 된다.

### KO

```
• 화면을 꺼도 디깅이 이어집니다. 앱을 나가거나 주머니에 넣어도 노래가 계속 나와요.
• 잠금화면과 알림에서 바로 조작할 수 있어요. 이어폰 버튼이나 차 오디오로 다음 곡으로 넘겨도 됩니다.
• 화면을 꺼두면 한 곡이 끝날 때 알아서 다음 곡으로 넘어가요. 손대지 않아도 디깅이 계속됩니다.
• 잠금화면에서 마음에 드는 곡을 바로 하입할 수 있어요.
```

### EN (보류 — 등록정보가 KO만이라 지금은 안 올린다)

```
• Digging keeps going with the screen off. Leave the app or pocket your phone and the music keeps playing.
• Control it from the lock screen and the notification. Skip with your earbuds or your car stereo.
• With the screen off, each track rolls into the next one on its own. Digging continues untouched.
• Hype a track right from the lock screen.
```

---

## 1.1.2 (versionCode 11)

기준: `versionCode 8` (1.0.1, 마지막으로 Play에 올라간 빌드).

### KO

```
• 시작 화면이 바뀌었어요. 곡을 눌러 들어보고 마음에 드는 3곡을 고르면 첫 피드부터 그 소리로 이어집니다. 찾는 곡이 없으면 검색해서 골라도 돼요.
• 픽 만들기: 하입한 곡이 날짜별로 정리되고, 고르는 중에 바로 들어볼 수 있어요.
• 내가 만든 픽이 몇 번 재생됐는지 카드에 표시됩니다.
• 알림을 누르면 이번 주 큐레이션이나 내 픽으로 바로 갑니다.
• 픽이 올라가지 않았는데 올라간 것처럼 보이던 문제를 고쳤어요.
```

### EN (보류 — 등록정보가 KO만이라 지금은 안 올린다)

```
• New start: play a few tracks, pick the three you like, and your first feed follows that sound. Can't find one? Search for it.
• Making a pick: your hypes are sorted by day, and you can play them while you choose.
• Your picks now show how many times people played them.
• Notifications now open the weekly set or your picks directly.
• Fixed a pick looking posted when the server had rejected it.
```
