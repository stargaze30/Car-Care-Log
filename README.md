# Car Care Log — Java/XML + Room

기존 첨부 ZIP을 참고해 만든 별도 네이티브 Android 프로젝트입니다. 원본 ZIP과 기존 소스는 변경하지 않았습니다.

## 이번 요청 반영

- 로그인 화면·회원가입·계정·Supabase 연결 없이 홈으로 바로 실행합니다.
- 지도, 주소 검색, 위치 권한, 외부 API 호출을 사용하지 않습니다.
- 주유·정비·튜닝·드라이브 메모의 **장소명과 주소는 직접 입력하는 선택 항목**입니다.
- 두 필드를 모두 비워서 저장할 수 있고, 입력한 뒤 다시 지워도 저장됩니다.
- 날짜, 주유량, 비용, 정비/튜닝 항목, 증상/메모 내용 등 기록 자체에 필요한 입력은 검증합니다.
- 데이터는 Room DB `car-care.db`에 차량별로 저장합니다. INTERNET 권한은 없습니다.

## 포함한 기능

차량 추가/전환/수정/삭제, 주유·정비·튜닝·증상·메모·주행거리 CRUD, 검색·유형 필터, 기본 17개 정비 항목 및 16개 교체 주기, 월별 지출과 연비, 단위·테마, 전체 JSON 백업/복원, 현재 차량 CSV 내보내기를 구현했습니다. 초기 차량명/모델/주행거리는 기존 기본 설정(M340i / BMW M340i Pro LCI2 / 18,420km)을 따릅니다. 실제 사용자의 원본 JSON 기록은 앱에 넣지 않았습니다.

웹 JSON(version 1)은 새 차량으로 추가합니다. 기존 Android 전체 JSON(schemaVersion 2)은 사용자 확인 후 전체 차량을 복원합니다. 10MB 이하 백업을 검증한 뒤 DB 트랜잭션으로 반영합니다. 장소·주소가 없는 옛 백업도 가져올 수 있습니다. 엔진오일/오일필터 기록 쌍과 교체 규칙 정규화, 정비 연결 재매핑을 포함합니다.

평균 연비는 원래 웹의 주유 구간별 산술평균을 따릅니다. 교체 임박은 거리/시간 진행률 90% 기준입니다. 실제 만탱크 연비를 보장하는 지표는 아닙니다.

화면은 Android Views와 XML로 다시 구성했습니다. 원본 웹 화면의 픽셀 단위 재현이나 모든 세부 동작의 동등성 검증까지 완료한 것은 아닙니다. HTML/JS를 실행하는 WebView는 사용하지 않습니다. 앱은 기존 WebView 앱과 다른 패키지(`com.carcare.nativeapp`)로 설치되어 기존 앱 데이터를 덮어쓰지 않습니다. 이전 데이터는 JSON으로 가져오세요.

## Android Studio에서 열기

1. 이 폴더(`settings.gradle`이 있는 폴더)를 Android Studio에서 엽니다.
2. SDK 36과 Android Studio 내장 JDK를 사용해 Gradle 동기화를 마칩니다.
3. app을 선택하고 에뮬레이터 또는 휴대폰에서 실행합니다.

Java 17, minSdk 26(Android 8.0), compile/targetSdk 36, AGP 9.3.2, Gradle 9.5.0, Room 2.8.4를 사용합니다. Java `annotationProcessor` 구성입니다. 개발 도구와 의존성을 처음 받는 과정에는 인터넷이 필요할 수 있습니다. 설치된 앱의 기록 관리에는 인터넷이 필요하지 않습니다.

```sh
./gradlew assembleDebug assembleDebugAndroidTest lintDebug
```

`local.properties`와 기기 SDK 경로는 ZIP에 넣지 않았습니다. Android Studio가 사용자 환경에 맞게 설정합니다. `.env`, API 키, Git 이력, 캐시, 빌드 결과, 서명 개인키도 소스 ZIP에 없습니다. 별도 제공 APK는 테스트용 debug 빌드입니다.

## 주요 파일

- `app/src/main/res/layout/`: 홈 틀, 기록/차량/교체주기 입력 XML.
- `MainActivity.java`: 네이티브 화면·선택 입력·파일 선택기.
- `Entities.java`, `CarDao.java`, `CarDatabase.java`: Room 테이블과 SQL.
- `CarRepository.java`: 저장 검증·차량 분리·트랜잭션.
- `Domain.java`: 기본값·날짜·주기·연비 계산.
- `Backup.java`: 기존 JSON 호환·복원·CSV.
- `app/schemas/`: Room 버전 1 스키마. 향후 구조 변경 시 Migration을 추가하세요.

## 검증 범위

`assembleDebug`, `assembleDebugAndroidTest`, `lintDebug`가 통과했습니다. Lint 오류는 없으며, 한국어 문자열 직접 사용·접근성 라벨·아이콘 형식 등 경고가 남아 있습니다.

Pixel 10 Pro 에뮬레이터(API 37.1)에서 실제 입력 화면과 Room을 대상으로 23개 검사를 통과했습니다. 네 가지 기록의 빈 장소/주소 저장, 직접 입력 저장, 입력 후 비우기, 필수 숫자 검증, 로그인 없는 시작, INTERNET 권한 없음, JSON 왕복, 주소 없는 옛 JSON, 손상된 백업 거부, DB 재오픈·Activity 재실행 후 저장 유지가 포함됩니다. 실제 휴대폰과 Android 8~16 전체 버전, 시스템 파일 선택기를 통한 수동 파일 왕복은 별도로 확인하지 않았습니다.

테스트는 이전 DB 내용을 내보내 두었다가 finally에서 복원합니다. 유일한 실제 기록이 들어 있는 휴대폰에서는 테스트를 실행하지 말고 에뮬레이터를 사용하세요.

앱 삭제나 데이터 초기화 전에는 설정의 전체 JSON 내보내기를 사용하세요. 자동 클라우드 백업/기기 이전은 비활성화했습니다.
