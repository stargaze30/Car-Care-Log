# 개발 안내 — 어디를 고치면 되나

## 폴더 구조

```
app/src/main/java/com/carcare/nativeapp/
├── CarCareApp.java              앱 전체 공용 객체 (DB 저장소, 백그라운드 스레드)
├── dev/SampleData.java          ⚠️ 개발용 샘플 데이터 (제출 전 삭제, README 참고)
├── domain/                      ★ 화면과 무관한 규칙·계산 (JVM 단위 테스트 가능)
│   ├── RecordType.java          기록 종류(주유·정비·…)와 종류별 입력 칸 여부
│   ├── Catalog.java             선택지 목록 (유종, 브랜드, 증상 분류, 테마 …)
│   ├── VehicleModels.java       브랜드별 대표 차종 (자동완성)
│   ├── VehicleSpecs.java        내 차 정보 기본 항목, 최근 엔진오일 정보
│   ├── CostComparison.java      같은 정비 항목의 지난번 비용과 비교
│   ├── Validation.java          입력값 검사 + 한국어 오류 메시지
│   ├── MaintenanceItems.java    정비 항목 이름, 기본 교체 주기
│   ├── DueCalculator.java       교체 시기(지남/임박/관리 중) 계산 + 거리 기준 도달 예상일
│   ├── DrivingPace.java         주행 패턴: 하루 평균 주행거리, 도달 예상일, 주행거리 기록이 오래됐는지
│   ├── Reminders.java           알림을 보낼지 정하는 규칙 (교체 알림·주행거리 알림)
│   ├── SymptomReport.java       증상 리포트에 들어갈 내용 (표·사진·녹음·참고 이력)
│   ├── ReceiptParser.java       영수증 글자 → 날짜·비용·정비소·항목·오일 정보 (규칙, ReceiptParserTest)
│   ├── Places.java              기록 좌표(extraJson의 locationLat/Lng, 웹 버전과 같은 키)·geo: 지도 주소·주소 다듬기
│   └── VehicleStats.java        주행거리·연비·지출 통계
├── data/                        ★ 저장
│   ├── entity/                  Room 테이블 (Vehicle, Entry, Rule, Preferences)
│   ├── CarDao.java              SQL
│   ├── CarDatabase.java         DB 정의 + 버전
│   ├── Migrations.java          DB 버전 업그레이드 SQL
│   ├── CarRepository.java       저장·삭제 (검증 + 트랜잭션)
│   ├── AttachmentFiles.java     사진·녹음 파일 위치 (files/attachments, 입력 중엔 attachments-pending) + 정리
│   ├── GarageSnapshot.java      화면이 그리는 데이터 한 묶음
│   └── backup/                  JSON 백업·CSV, 파일 읽기/쓰기
├── notify/                      ★ 알림
│   ├── ReminderScheduler.java   매일 설정한 시각에 확인 예약 (정확한 알람, AlarmManager)
│   ├── ReminderReceiver.java    예약 시각 / 재부팅·업데이트 때 불림 → Worker 실행 또는 다시 예약
│   ├── ReminderWorker.java      모든 차량 확인 → 알림, 끝나면 다음 날 예약 (WorkManager)
│   └── Notifications.java       알림 채널·권한·알림 모양. 누르면 MainActivity.openIntent로 화면 이동
├── widget/                      ★ 홈 화면 위젯
│   ├── CarWidget.java           AppWidgetProvider: RemoteViews로 그리기, 버튼 → MainActivity.openIntent
│   └── WidgetSummary.java       위젯 글자 (차량·주행거리·교체 항목 2개, WidgetSummaryTest)
└── ui/                          ★ 화면
    ├── MainActivity.java        하단 탭 전환, 테마, 알림·바로가기·위젯으로 열릴 때 화면 이동(handleOpenRequest)
    ├── GarageViewModel.java     화면들이 공유하는 상태 + 저장 작업 목록
    ├── common/                  공용: 탭 부모 클래스, 카드, 숫자 표시, 날짜 선택(DateFields), 캘린더 일정(CalendarEvents),
    │                            현재 위치→주소(CurrentPlace: LocationManager+Geocoder), 지도 앱 열기(MapLink), View 도우미
    ├── onboarding/              첫 실행 차량 등록 (차량이 하나도 없을 때만)
    ├── attach/                  사진·녹음·영수증: CameraActivity(CameraX), AttachmentEditor(증상 칸), ReceiptFiller(영수증으로 채우기),
    │                            ReceiptReader(ML Kit 한국어 글자 인식), Photos, AudioRecorder/Player
    ├── report/                  증상 리포트: ReportPdf(PdfDocument로 A4 그리기), ReportDialog(공유·파일로 저장)
    ├── home/ history/ care/ stats/ settings/   탭 하나 = 폴더 하나
    │   └── history/             기록 목록은 RecyclerView: RecordAdapter(카드) + HistoryHeaderAdapter(제목·필터·검색)를 ConcatAdapter로
    │   └── stats/chart/         직접 그린 그래프 View (StackedBarChartView, LineChartView, ChartMath)
    └── editor/                  입력창 (기록, 차량, 교체 주기). EditorDialog가 공통 틀(editor_sheet.xml: 제목·삭제·닫기, 스크롤 폼, 아래 고정 [취소][저장]), VehicleForm은 등록 화면과 공용

app/src/main/res/layout/
├── activity_main.xml            앱 틀
├── fragment_*.xml               탭 화면 하나씩
├── item_*.xml                   목록에 반복되는 카드
├── item_due_basis.xml           교체 카드 안의 기준 한 줄 (주행거리·기간에 include)
├── editor_sheet.xml             입력창 공통 틀 (위만 비운 전체 시트, 스타일 EditorSheet)
├── *_editor.xml                 입력창 폼 (editor_sheet의 formHost에 들어감)
└── vehicle_form.xml             차량 입력 칸 (등록 화면·수정 창이 include로 공유)
```

## 데이터 흐름

```
버튼 클릭 (Fragment / EditorDialog)
  → GarageViewModel.saveXxx()          백그라운드 스레드로 넘김
    → CarRepository.saveXxx()          Validation 검사 → Room 저장
  → 새 GarageSnapshot 발행 (LiveData)
→ 모든 탭의 render(garage)가 자동 호출되어 화면 갱신
```

## 자주 하는 작업

### 화면에 표시되는 글자·색 바꾸기
- 글자: 해당 `res/layout/*.xml`에서 바로 수정
- 색: `res/values/colors.xml`(라이트), `res/values-night/colors.xml`(다크)
- 글자 크기·버튼 모양: `res/values/styles.xml`의 `Text.*`, `Button.*`, `Card`

### 기록 입력 칸 추가 (예: 엔진오일 규격)
1. `data/entity/Entry.java`에 필드 추가
2. `data/CarDatabase.java`의 `version`을 1 올리고 `Migrations.java`에 `ALTER TABLE` 추가 (파일 안 예시 참고)
3. `res/layout/record_editor.xml`에 입력 칸 추가
4. `ui/editor/RecordEditorDialog.java`: `configureFields()`(언제 보일지) → `fillFields()`(기존 값) → `readForm()`(저장 값)
5. 필요하면 `Validation.entry()`에 검사 추가, `BackupCodec`의 `parseEntry()`/`entryJson()`에 JSON 필드 추가
6. 빌드하면 `app/schemas/.../2.json`이 생깁니다. 함께 보관하세요.

> ⚠️ Migration 없이 version만 올리거나, version을 안 올리고 필드만 추가하면 기존 사용자 앱이 실행 중 종료됩니다.

### 선택지 추가 (예: 브랜드)
`domain/Catalog.java`의 목록에 `new Choice("key", "표시 이름")` 한 줄. key는 DB에 저장되므로 한 번 정하면 바꾸지 마세요.
그 브랜드의 차종 자동완성은 `domain/VehicleModels.java`에 `put("key", "차종1", "차종2", …)`.

### 모양·색 바꾸기
- 모서리: `res/values/dimens.xml` — 창(대화상자·달력·펼침 목록) `window_corner`, 버튼 `button_corner`, 카드 `card_corner`
- 상태 칩·막대 색(관리 중/임박/지남): `colors.xml`의 `status_*`. 색만으로 구분하지 않게 항상 글자와 함께 씁니다.
- 작은 칩 모양: `styles.xml`의 `Chip`, 진행률 막대: `ProgressBar` (테마의 `linearProgressIndicatorStyle`)
- 그래프 색: `colors.xml`의 `chart_fuel` / `chart_maintenance` / `chart_tuning` (라이트·다크 각각). 색약 구분 검증을 거친 값이니 바꿀 때 주의하세요.

### 그래프 추가
`ui/stats/chart/`의 View를 XML에 넣고 `setData(...)`로 값을 넘깁니다. 계산은 `domain/VehicleStats`에 두면 단위 테스트가 쉽습니다.
- 막대(여러 계열 누적): `StackedBarChartView` — `Bar(이름, 값1, 값2, …)` 목록 + 계열 색
- 꺾은선(한 계열): `LineChartView` — `Point(이름, 값)` 목록 + 평균선(선택)

### 입력칸 제목 (필수·선택 표시)
`<com.carcare.nativeapp.ui.common.FieldLabel style="@style/Label" android:text="비용 (원) · 필수" />`처럼 쓰면
" · 필수"는 작은 빨간 글씨, " · 선택"은 작은 회색 글씨로 바뀝니다. 코드에서 `setText`해도 같습니다.

### 정비 항목 (드롭다운)
정비 기록의 항목 드롭다운 = 차량의 정비 항목(Rule) + "기타" (`MaintenanceItems.choicesFor`).
관리 탭 "+ 정비 항목 추가"로 Rule을 만들면 자동으로 드롭다운에 나옵니다. 교체 주기(거리·기간)는 비워도 됩니다.

### 내 차 정보 항목 추가
`domain/VehicleSpecs.java`의 `PRESETS`에 `new Preset("key", 묶음, "이름", "예: …")` 한 줄. 편집 창에는 묶음 소제목 아래 자동으로 나옵니다.
`GROUP_OTHER` 묶음은 관리 탭 카드의 "자세히 보기"에, 타이어·와이퍼 묶음은 `tire()`·`wiper()` 요약 줄에 들어갑니다.

### 카드 머리말의 기간 선택 버튼
`style="@style/Button.Dropdown"` 버튼 + `Ui.showMenu(버튼, 선택지, 고른위치 -> {...})`. 통계 탭의 월별 지출·지출 요약 참고.

### 날짜 입력 칸 추가
XML에 `EditText`(`android:inputType="none"`)를 두고 코드에서 `DateFields.attach(칸, FragmentManager, "제목")`.
입력창(DialogFragment) 안이면 `getChildFragmentManager()`를 넘기세요.

### 알림 조건 바꾸기
언제 보낼지는 `domain/Reminders.java`(단위 테스트: `RemindersTest`), 알림 글·모양은 `notify/Notifications.java`.
하루 평균 주행거리를 구하는 기간(180일)·최소 기간(14일)·"오래됨" 기준(30일)은 `domain/DrivingPace.java` 맨 위 상수.
개발 중에는 설정 탭 개발용 카드의 "알림 지금 확인"으로 바로 확인할 수 있습니다(이미 보낸 기록 무시).

### 홈 화면 위젯·앱 바로가기 고치기
- 위젯 모양: `res/layout/widget_car.xml` (RemoteViews라 LinearLayout·TextView·ImageView 같은 기본 뷰만 가능), 크기: `res/xml/car_widget_info.xml`
- 위젯 글자: `widget/WidgetSummary.java` (단위 테스트: `WidgetSummaryTest`). 보여 줄 항목 수는 `DUE_ROWS`
- 갱신: 저장할 때마다 `GarageViewModel.change()`가, 매일 알림 확인 때 `ReminderWorker`가 `CarWidget.update…`를 부릅니다
- 앱 바로가기: `res/xml/shortcuts.xml`. 새 바로가기는 extra `open` 값을 정하고 `MainActivity.editorFor()`에 한 줄 추가
- 위젯·바로가기에서 열 화면 이름은 `MainActivity.OPEN_*` 상수

### 영수증 인식 규칙 고치기
`domain/ReceiptParser.java`: 총액 줄 키워드(`PAID_KEYWORDS`, `TOTAL_KEYWORDS`), 정비 항목 다른 이름(`ALIASES`), 정비소 이름 힌트(`SHOP_HINTS`).
비용은 "결제금액·합계" 줄의 금액만 씁니다(없으면 0). 화면에 보여 줄 금액 후보는 `costChoices()`.
같은 줄 이어 붙이기·기울기 바로잡기는 `ui/attach/ReceiptReader.lines()` (기기 테스트: `ReceiptOcrTest`, ±4°·±8° 기울인 영수증).
채운 칸의 "영수증" 표시는 `FieldLabel.setFromReceipt()`, 칸 채우기·표시는 `RecordEditorDialog.applyReceipt()`, 금액 버튼은 `ReceiptFiller.onCostChanged()`.
실제 영수증에서 잘못 읽은 줄을 `ReceiptParserTest`에 넣고 고치면 됩니다. ML Kit가 0을 O로 읽는 것처럼 글자 인식이 틀리는 경우도 여기서 보정합니다.
ML Kit 라이브러리가 넣는 INTERNET 권한은 `AndroidManifest.xml`에서 `tools:node="remove"`로 뺐습니다(모델이 앱 안에 있어 필요 없음).

### 새 탭 추가
1. `res/layout/fragment_새탭.xml`
2. `ui/새탭/새탭Fragment.java` — `GarageFragment` 상속, `bindViews()`·`render()` 구현
3. `res/menu/bottom_navigation.xml`에 메뉴 항목, `MainActivity.createTab()`에 한 줄

### 새 저장 작업 추가
`CarRepository`에 메서드 → `GarageViewModel`에 같은 이름의 메서드(`change(...)` 사용) → 화면에서 호출.

## DB 버전 기록

| 버전 | 변경 | Migration |
|---|---|---|
| 1 | 최초 (vehicles, entries, rules, preferences) | — |
| 2 | vehicles.modelYear (연식) 추가 | `MIGRATION_1_2` |
| 3 | entries에 partInfo·oilViscosity·oilSpec·oilLiters, vehicle_specs(내 차 정보) 표 추가 | `MIGRATION_2_3` |
| 4 | rules에 remindDays·remindedKey(다음 교체 알림), preferences에 odometerReminder·odometerPromptedOn(주행거리 알림) | `MIGRATION_3_4` |
| 5 | preferences에 reminderTime(알림 시각, 기본 09:00) | `MIGRATION_4_5` |
| 6 | attachments(기록에 붙인 사진·녹음, 기록 삭제 시 CASCADE) 표 추가 | `MIGRATION_5_6` |

DB 버전을 올리면 이 표와 `androidTest/MigrationTest`에 한 줄씩 추가하세요.

## 빌드·테스트

Android Studio에서 프로젝트 폴더를 열고 실행하면 됩니다. 터미널에서는:

```sh
./gradlew assembleDebug              # APK 빌드
./gradlew testDebugUnitTest          # 계산·검증·백업 단위 테스트 (에뮬레이터 불필요, 수 초)
./gradlew connectedDebugAndroidTest  # 기기/에뮬레이터에서 DB·화면 테스트 (⚠️ 끝나면 앱을 삭제함 → 기기의 기록도 사라짐)
./gradlew lintDebug                  # 코드 검사
```

- 단위 테스트: `app/src/test/` — domain, backup, widget
- 기록을 지우지 않고 기기 테스트를 돌리려면: `./gradlew assembleDebug assembleDebugAndroidTest` 후 두 APK를 `adb install -r`로 설치하고 `adb shell am instrument -w com.carcare.nativeapp.test/androidx.test.runner.AndroidJUnitRunner`
- 기기 테스트: `app/src/androidTest/` — **메모리 DB를 쓰므로 실제 휴대폰에서 돌려도 기록이 지워지지 않습니다.** `MigrationTest`는 옛 DB → 새 DB 업그레이드를 검사합니다.

## 버전 정보

Java 17 · minSdk 26 · compile/targetSdk 36 · AGP 9.4.1 · Gradle 9.6.0 · Room 2.8.4 · WorkManager 2.10.0 · RecyclerView 1.4.0 · CameraX 1.6.2 · ML Kit 한국어 글자 인식 16.0.1 · AppCompat 1.8.0 · Material 1.14.0
라이브러리 버전은 `gradle/libs.versions.toml` 한 곳에서 관리합니다.
