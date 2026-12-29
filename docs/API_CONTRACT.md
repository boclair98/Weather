# 날씨한편 웹·구독·기관 연계 API 계약

메일의 #forecast 링크는 URL 조각에 행정구역, 기상 격자와 예보 일시만 둔다. 날짜가 범위 밖이면 오늘로 돌아가 안내한다. #manage-subscription은 해당 브라우저의 로그인 계정에만 연결한다. 로그인 복귀 의도는 같은 탭에서 30분간만 사용한다. 정기 수신 시간 키를 생략하면 기존 기본값을 사용하고 선택한 시간의 명시적 null과 중복은 거절한다. 관리 변경을 처리하는 동안 다른 변경과 삭제는 동시에 요청하지 않는다. 미리보기·첫 발송·위험 조회도 해당 날짜별로 마지막 정상 자료를 선택한다. 23시 정시가 지난 뒤에만 오늘 편지의 기준일을 내일로 넘긴다. 자료 누락만으로는 날짜를 바꾸지 않는다.

같은 격자·지역에서 새 실황이 자료 없음(03)이면, 보관한 관측보다 더 최신인 직전 정시 회차만 추가 요청한다. 성공한 직전 회차는 원래 관측 시각과 함께 보관한다. 새 회차의 성공으로 저장하지 않는다. 통신 장애·한도 초과에는 이전 회차까지 요청을 늘리지 않는다. 저장 위치가 없는 로그인 사용자는 구독 중이거나 일시정지한 계정에 한해 저장된 구독 지역을 복원한다.

2026-12-30 변경 기준. [기상청 단기예보 조회서비스](https://www.data.go.kr/data/15084084/openapi.do)의 2026-10-19 활용 가이드에 따라 초단기실황은 한국 시간 매시 10분부터 이번 정시, 그 전에는 직전 정시를 요청합니다. 발표가 늦으면 같은 위치의 직전 관측을 이전 자료로 구분하고 다음 조회에서 새 정시를 다시 시도합니다. 기상청 ±900 이상 결측값은 수치·등급으로 쓰지 않으며 강수 형태 4~7의 소나기, 빗방울, 빗방울과 눈날림, 눈날림을 구분합니다. 요청한 날짜의 6개 기상 필드가 통째로 누락된 회차는 정상 캐시를 덮지 않습니다. 같은 회차의 동시 요청은 실패도 공유하며 이후 재시도는 가능합니다.

구독 신청과 수신 시각 변경은 켠 시간대 하나 이상, 각 시각 입력과 분 단위 중복 여부를 확인합니다. 기존 구독은 자동 변경하지 않습니다. 주소나 격자가 달라지면 직전 지역 위험 알림의 중복 기록을 초기화합니다.

[이번 검증](RELEASE-20261230.md), [기존 검증 환경과 결과](RELEASE-20261227.md), [개인정보 처리 범위](PRIVACY.md), [장애 대응](OPERATIONS.md)을 함께 확인합니다. 요청과 응답 시각은 한국 현지 날짜 기준입니다. 오프셋이 있는 시각과 UTC 시각은 한국 시간으로 변환합니다.

## 날씨 편지의 대표 시각

- 날짜·발표 회차가 다른 시간별 자료와 대표 예보를 합치지 않습니다. 양쪽 중 한쪽만 발표 시각을 확인할 수 있는 경우도 같습니다.
- 같은 회차·날짜·시각의 자료가 서로 다르면 메일 상단과 시간표가 다른 기온·강수 형태를 안내하지 않도록 같은 시간별 예보를 사용합니다. 정상 대표 예보에 이전 시간별 자료를 섞지 않습니다. 적용 여부는 `hourlyNotice`에 표시합니다. 미래 시각의 비·눈은 해당 시각의 예보와 준비물에 반영합니다.

## 지역 선택과 기상특보

- `GET /api/locations/search?query=대전%20유성구`의 목록은 행정구역 정확 일치를 우선합니다. `kind`는 `REGION`·`ADDRESS`·`STATION`·`PLACE`이며, `partial`은 일부 검색 경로 실패, `localFallback`은 내장 목록 사용입니다. `choiceId`는 목록에서 사용자가 선택한 장소를 다음 요청의 검색 결과와 대조할 때만 씁니다. 계정 권한을 나타내지 않습니다.
- `GET /api/weather/warnings?locationName=대전광역시%20유성구`와 일별 자료의 `warningReport`를 함께 사용합니다. `region`은 요청 지역, `fetchedAt`은 조회, `bulletinAt`은 발표문, `referenceAt`은 현황 기준 시각입니다. `alerts[]`는 특보명·발표 구역과 확인 여부, `announcedAt`·`effectiveAt`·`appliesFrom`·`endsAt`을 구분합니다. 미확인 시각은 비워 두며 종료 미확인은 임의로 잘라내지 않습니다. 같은 현황 기준시각의 발표가 여러 건이면 가장 최근 전국 현황과 해당 지역의 개별 변경문을 구별합니다. 이전 변경문과 현재 구역 사이에 해제 또는 구역 미확인이 있으면 앞선 시간을 연결하지 않습니다.
- `ACTIVE`는 적용 중인 특보가 확인된 상태, `SCHEDULED`는 발효 예정, `CHECK_AREA`는 세부 구역 확인 필요, `NONE`은 확인한 자료에 해당 지역 특보 없음입니다. `UNKNOWN_REGION`은 지역 특정 실패, `UNAVAILABLE`은 조회·해석 실패 또는 불완전한 원천입니다. 일부 확인한 특보가 함께 올 수 있습니다. [공식 상세](https://www.weather.go.kr/w/special-report/overall.do)와 [특보 구역](https://www.weather.go.kr/w/forecast/guide/wrn-area.do)을 우선합니다.
- `GET /api/routes/briefing`은 출발·목적지 검색어 `originQuery`·`destinationQuery`와 각 선택 ID `originChoice`·`destinationChoice`, `targetDate`·`departureTime`·`durationMinutes`를 받습니다. 모호하거나 변경된 결과는 재선택합니다. 사용자가 입력한 1~1440분 또는 권한이 있는 경우 자동차 경로 예상 시간을 사용합니다. 오늘부터 모레까지 출발·도착 지점의 예보이며 이동 중 전체 경로의 실황을 보장하지 않습니다.

## 설명 가능한 맞춤 날씨 필드

`GET /api/weather/daily`의 각 시간대 날씨와 관련 브리핑 응답은 다음 파생 필드를 포함합니다. 기존 필드명은 유지하며, 결측 상태를 명시적으로 확장합니다. 숫자가 항상 존재한다고 가정한 소비자는 아래 `null`·`-1`·`UNAVAILABLE` 처리를 먼저 반영해야 합니다.

| 필드 | 타입 | 의미 |
| --- | --- | --- |
| `outingScore` | number | 필수 예보 자료가 있을 때 20~100; 자료 부족 시 `-1`이며 유효한 점수가 아님 |
| `outingScoreLabel` | string | 정상 점수 등급 또는 `자료 부족` |
| `personalizedFeelsLikeTemperature` | number 또는 null | 체감 성향을 반영한 판단용 기온; 원천 기온이 없으면 `null` |
| `personalizationSummary` | string | 적용한 활동 목적·체감 성향 설명 |
| `decisionExplanation` | string | 가장 영향이 큰 위험 요약 |
| `riskFactors` | array | 영향도 내림차순의 위험 근거 |

`riskFactors[]`는 `code`, `label`, `severity`, `scoreImpact`, `evidence`, `action`을 포함합니다. 필수 자료가 갖춰졌을 때 `scoreImpact`의 합을 100에서 차감하고 결과를 20~100으로 제한합니다. `outingScore == -1`은 0점 또는 최저 위험이 아니라 계산 불가이며, 그래프·순위·평균·추천에서 제외해야 합니다. 소비자는 알려지지 않은 `code`를 무시해야 하며, 문구가 아닌 `code`를 분석 키로 사용해야 합니다.

일별 비교 대상 시간대 중 기온·강수확률·강수형태·습도·풍속·하늘상태의 필수 자료를 갖춘 항목이 없으면 `bestPeriod: "UNAVAILABLE"`, `bestPeriodLabel: "자료 부족"`, `bestOutingScore: -1`을 반환합니다. 유효한 최적 시간대나 `-1점`으로 보여주지 말고 비교 자료가 부족하다고 안내해야 합니다. 원래 문자열형인 `WeatherDto`의 누락 측정값은 `"-"` 표기를 유지합니다.

활동 목적은 `DAILY`, `COMMUTE`, `OUTDOOR`, `FORMAL`, 체감 성향은 `NONE`, `COLD`, `HEAT`입니다. 기본값은 각각 `DAILY`, `NONE`입니다.

- 한 시각의 `outingScore`는 그 시각의 위험 요소를 반영합니다. `holdReason`에 사유가 있으면 비교값이 있더라도 외출을 권하지 않습니다. 특보 적용 구간, 특보 미확인, 과거 자료 사용, 강한 추위·더위·바람, 강수, 관측 가능한 나쁜 대기질과 여러 위험을 함께 봅니다. 수치와 경계는 제품 내 비교용입니다.
- 일별 요약은 남은 대표 시각 중 권할 수 있는 시각만 고릅니다. 자료는 있지만 모두 보류하면 `bestPeriodLabel`은 `추천 보류`, `bestPeriod`는 `UNAVAILABLE`, `bestOutingScore`는 -1입니다. 대표 시각을 평가했지만 후보가 하나도 없으면 플래너의 `recommendedDayLabel`과 `recommendedPeriodLabel`은 `추천 보류`이고, 평가할 대표 시각도 없으면 `자료 부족`입니다. 플래너의 `averageScore`는 계산 가능한 아침·점심·저녁 대표 예보 점수의 평균, `bestPeriodScore`는 권할 수 있는 대표 시각 한 곳의 값입니다.
- `GET /api/weather/decision-window`는 희망일·시각과 전후 허용 분, 활동 시간 전체를 비교합니다. 중간 정시가 누락된 후보를 제외하고 걸치는 시간별 점수 중 최저값을 씁니다. 후보 기온은 시작 시각에 대응한 예보, 강수확률과 풍속은 구간 최댓값입니다. 적합한 후보가 없으면 `recommendedStart`와 `recommendedEnd`는 null, `recommendedScore`는 -1입니다. 희망 시각이나 조건을 고치면 이전 캘린더 결과는 무효입니다.
- 각 후보의 `apparentTemperature`는 출발 시각에 해당하는 예보의 체감온도(성향 반영, °C)입니다. `scoreBasis.forecastAt`은 구간 최저점이 나온 정시의 한국 시각과 날짜(+09:00)입니다. 동점이면 앞선 정시를 씁니다. `scoreBasis.base`에서 `factors[].scoreImpact`의 합계를 빼되 `floor`보다 작게 내리지 않습니다. 감점 대상이 없는 경우 `factors`는 빈 목록입니다. 특보 등으로 보류한 구간은 점수를 근거로 추천하지 않습니다. 보류 사유는 구간에서 먼저 확인한 위험으로, 최저점 시각과 다를 수 있습니다.
- 후보별 `warnings`는 구간에 걸치는 공식 특보를 따로 보존합니다. 끝나는 시각에 발효한 특보는 그 구간에서 제외합니다. `scoreBasis.airObservation`은 공기질 감점이 있을 때만 측정소 이름과 관측 시각을 담습니다. `forecastAt`을 공기질의 측정 시각으로 사용하지 않습니다.

## `GET /api/weather/current`

웹 화면에서 사용하는 최신 실황 API입니다. 기존 `WEATHER_API_KEY`로 기상청 `getUltraSrtNcst`를 호출하므로 별도 인증키가 필요하지 않습니다.

```http
GET /api/weather/current?nx=61&ny=125&locationName=강남역
```

응답은 관측시각, 현재 기온, 체감온도, 습도, 풍속, 1시간 강수량·강수형태와 행동 안내를 포함합니다. 실황 원천 연결이 지연되면 최대 2시간 이내의 마지막 정상자료를 `fallback: true`로 명확히 표시합니다. 실황 조회 실패는 시간별·3일 예보 응답에 영향을 주지 않습니다.

`oneHourPrecipitation` 누락은 `"-"`, `precipitationType` 누락은 `"정보 없음"`입니다. 이를 0mm·비 없음·맑음으로 대체하면 안 됩니다. 같은 격자라도 요청 지역명이 다른 관측 캐시와 fallback은 구분합니다. 비정상 기온·습도·풍속은 정상 관측으로 반환하지 않습니다.

## 대기질 보조 필드 (`WeatherDto`)

| 필드 | 의미 |
| --- | --- |
| `pm10Value`, `pm25Value` | 에어코리아 1시간 농도. 결측·장비점검은 `"-"` |
| `pm10Grade`, `pm25Grade` | 해당 농도와 같은 1시간 등급(`pm10Grade1h`/`pm25Grade1h`). 1~4; 원천에 없으면 빈 문자열. 24시간 등급을 대체 사용하지 않음 |
| `airQualityObservedAt` | 측정소 관측시각, `+09:00` 오프셋 포함. 없으면 `"-"` |
| `airQualityStation` | 원천 측정소 이름, 확인할 수 없으면 `"-"` |
| `airQualityStatus` | `CURRENT`, `PARTIAL`, `DELAYED`(2시간 초과), `UNKNOWN_TIME`, `OBSERVATION_ONLY`(다른 날짜에 현재 관측을 참고), `UNAVAILABLE`. 시각 미확인·지연 또는 다른 날의 관측으로 해당 예보 시각의 대기질을 단정하지 않음 |
| `airQualityStationBasis` | `LOCATION_MATCH` 행정주소와 지점명 일치, `DISTRICT_MATCH` 같은 시군구 확인, `REGIONAL_REFERENCE` 같은 시도 내 참고 자료, `UNAVAILABLE` 조회 불가. 최단거리를 계산하지 않음 |
| `airQualityStationArea`, `airQualityStationLabel` | 확인된 관할과 지점명. 관할은 시도까지만 확인될 수 있음. 표시명은 웹과 메일에서 공유 |

원천의 행 순서 대신 주소 일치 범위, 시각이 확인된 수치 유무, 최신 시각, 같은 시각의 유효 항목과 등급 수, 지점명 순으로 한 곳을 고릅니다. 행정주소에서 상호명은 제외합니다. 세종의 다른 읍면동, 시군구를 확인하지 못했거나 관할이 다른 지점은 시도 참고로만 표시합니다. 현지 추천·준비물·위험 알림에 쓰지 않습니다. 수집 당시 미래 시각은 캐시 보관 중에도 `UNKNOWN_TIME`을 유지합니다. 관할 자료와 갱신 절차는 [운영 문서](OPERATIONS.md#공기질-측정소-확인과-갱신)에 있습니다.

값과 등급은 독립적으로 누락될 수 있습니다. 등급을 농도에서 임의 추정하거나 일부 '좋음'만으로 전체 공기질을 좋다고 표시하지 않습니다. 한 항목의 확인된 나쁨 경고는 다른 항목의 누락 때문에 지우지 않습니다. 원천 필드 구분은 [공공데이터포털 에어코리아 API 명세](https://www.data.go.kr/data/15073861/openapi.do)를 따릅니다.

## `GET /api/weather/hourly`

```http
GET /api/weather/hourly?nx=61&ny=125&locationName=강남역&dayOffset=0
```

`dayOffset`은 `0`(오늘)·`1`(내일)·`2`(모레)를 지원하며 한국 날짜(`Asia/Seoul`)를 기준으로 계산합니다. `forecastDate`는 `yyyy-MM-dd`, `hours[].time`은 `HH:mm` 형식입니다. API는 선택 날짜에 확보한 예보를 반환하고, 웹과 메일은 KST 현재 분보다 지난 시각을 앞으로의 예보에서 제외합니다.

| 필드 | 타입·결측 계약 |
| --- | --- |
| `minimumTemperature`, `maximumTemperature` | 반환한 시간들에서 확인된 기온 범위, 정수 또는 `null`. 하루 최저·최고는 일별 DTO의 `tmn`·`tmx`를 사용. 이전 회차로 보충 시 `rangeSource`에 항목·발표·조회 시각 제공 |
| `maximumPrecipitationProbability` | 정수 또는 `null` |
| `hours[].temperature`, `hours[].precipitationProbability`, `hours[].humidity` | 정수 또는 `null` |
| `hours[].windSpeed` | 숫자 또는 `null` |
| `hours[].sky`, `hours[].precipitation`, `hours[].condition` | 하늘 상태, 강수 형태, 두 상태를 합친 설명. 강수 형태가 확인된 경우 흐림만 표시하지 않음 |
| `provenance` | 원천 출처·예보 발표·자료 조회 시각·완전성·fallback 여부 |

`null`은 자료가 없다는 뜻입니다. 0°C·0%·무풍·맑음으로 대체해서는 안 됩니다. 실제 0값은 유효한 자료이므로 일반적인 falsy 판정과 구별해야 합니다. 일부 시간의 강수확률이 없으면 확인된 값만 요약하되 모든 시간의 최대값인 것처럼 표시하거나 비가 오지 않는다고 판단하지 않습니다.

### 웹 지역 비교와 캐시

지역 비교는 기존 `/api/weather/hourly`만 사용합니다. 최대 3지역, 명시적 조회 시에만 호출하며 정확한 `forecastDate`·`hours[].time`이 맞아야 표시합니다. 누락된 시간을 가까운 시간으로 보간하지 않습니다. 지역별 오류와 부분 성공을 별도로 표현합니다.

서버 캐시 키는 격자·지역명·상대 날짜와 한국 기준 절대 예보일을 포함합니다. 브라우저는 `forecastDate=yyyy-MM-dd` 조회 매개변수로 한국 날짜별 HTTP/메모리 캐시를 나눕니다. 이 매개변수는 캐시 구분용이며 실제 조회 날짜 선택은 기존 `dayOffset` 계약입니다. fallback은 요청 날짜 원천자료가 있는 경우에만 허용합니다. 로컬 저장 예보는 같은 지역·예보일·저장 후 3시간 이내일 때만 사용합니다.

서비스워커는 API·계정 HTML·인증 쿼리를 캐시하지 않으며 공개 자산 allowlist만 저장합니다. 오프라인 문서는 개인정보 없는 `/offline.html`입니다.

## 날씨 편지의 표현 계약

로그인 전에도 `GET /api/weather/mail-preview`에 `nx`, `ny`, `locationName`, `dayOffset`과 활동·체감 선호를 보내 선택 지역의 `WeatherMailBriefingDto`를 확인합니다. 이 API는 구독·메일 전송을 하지 않습니다. 미리보기와 실제 날씨 메일 모두 섭씨를 사용합니다. 대표 예보와 시간별 예보가 다른 발표 회차인 것으로 확인되면 합치지 않습니다.

웹의 `weather-letter.js`와 메일의 `WeatherMailBriefingDto`는 기존 DTO에서 한 문장·기온·강수·공기질을 편집하며 모델 요청이나 새 뉴스 API를 사용하지 않습니다. 메일은 대표 예보와 `forecastDate`가 같은 시간별 자료만 결합하고 발송 분 이후 최대 6개를 시간순으로 표시합니다. 지난 시각의 대표 예보에 비가 있었다는 이유로 앞으로 우산이 필요하다는 헤드라인을 만들지 않습니다. 대표 예보의 기준시각은 그대로 표시합니다.

메일 날짜에 따라 오늘·내일·모레 표현을 구분합니다. 실제 내일 예보가 없으면 내일 변화 내용을 생성하지 않습니다. 예보 유효시각, 원천 발표시각, 애플리케이션 조회시각을 구분하며 원천의 `Instant`·오프셋 시각은 KST로 표시합니다. 시간별 조회 실패는 확인된 대표 예보를 지우지 않고 해당 부분만 이용 불가로 안내합니다. 메일은 표·인라인 스타일의 HTML과 일반 텍스트를 `multipart/alternative`로 구성합니다. 상세 관측과 특보 조회가 모두 비어 있어도 특보 현황 미확인 안내와 기상청 특보 원문 링크를 남깁니다.

- `details[].label`과 `text`에 전체 내용을 유지하고 `highlight`에 상단 요약을 보냅니다. `highlight`가 있으면 기온 아래에 표시합니다. 본문과 같으면 상세에서 반복하지 않습니다. 특보의 발표·발효는 적용 지역과 함께 요약하고 세부 구역과 현황 기준 시각은 원문 설명에 유지합니다.
- `forecastTimeLabel`은 원래 시각입니다. `displayTimeLabel`은 한국 시간 기준으로 해당 분이 지나면 ‘지난’을 함께 표시합니다.
- 시간별 자료에서 기온이 빠져도 확인된 눈과 바람으로 준비물을 안내합니다. 지난 예보의 준비물을 남은 시간에 적용하지 않습니다. 첫 편지·예약·위험 알림은 판단에 사용한 기상청 예보 원본을 시간표에도 사용합니다.
- `hourlyDataAvailable`은 표시할 최대 여섯 시각 중 기온·하늘과 강수·강수확률 하나라도 있는지 나타냅니다. 모두 결측이어도 원본 `hours`에 시각과 결측 표시를 보존하고 웹·HTML·텍스트에는 빈 표 대신 안내를 냅니다. `fallbackMessage`는 이전 자료 또는 확인할 예보가 부족한 상태를 구분합니다.

웹은 관측·일별·시간별 요청을 독립적으로 처리합니다. 지역/날짜가 변경되면 요청을 취소하고 응답 버전과 지역을 확인해 이전 결과·오류·로딩 종료가 현재 화면을 덮지 않게 합니다. 상세 플래너는 펼친 뒤 조회하며, 같은 지역의 유효 결과를 재사용합니다. 원천 실패 시 실패한 영역에서 다시 시도할 수 있습니다.

## `GET /api/v1/weather/briefing`

안정적인 기관 연계를 위한 버전 고정 API입니다.

요청 예시:

```http
GET /api/v1/weather/briefing?nx=60&ny=127&locationName=서울시청&activityType=COMMUTE
```

응답 헤더:

```text
X-Schema-Version: weather-briefing/1.0
X-Data-Source: KMA_VILAGE_FORECAST
X-Data-Freshness: FRESH | RECENT | STALE | STALE_FALLBACK
X-Data-Quality: VERIFIED | PARTIAL | DEGRADED
X-Request-Id: 요청 추적 ID
```

응답은 생성시각, 데이터 출처·발표시각·수집시각·완전성, 3일 브리핑과 이용상 주의사항을 포함합니다. 소비자는 알 수 없는 필드를 무시하고 `schemaVersion`의 major 변경을 호환성 경계로 사용해야 합니다.

오류는 `application/problem+json`으로 반환되며 `type`, `title`, `status`, `code`, `message`, `requestId`, `timestamp`를 포함합니다.

## 품질 의미

기온·하늘·강수 형태·강수확률·습도·풍속 6개 필드를 셉니다. 기관용 대표 시각 집계는 전달한 대표 시각 수, 시간별 응답은 첫 정시부터 마지막 정시까지의 시각 수(중간 누락 포함), 출발 비교는 비교 구간에 필요한 정시 수에 6을 곱해 분모로 씁니다. `completenessPercent`가 100이어도 관측·대기질·특보 유무, 예보의 적중률이나 하루 전체 시각 확보를 뜻하지 않습니다.

| qualityStatus | 기관용 대표 시각 집계 | 시간별·출발 비교 |
| --- | --- | --- |
| `VERIFIED` | 90% 이상 | 100% |
| `PARTIAL` | 70~89% | 70~99% |
| `DEGRADED` | 70% 미만 또는 이전 자료 | 70% 미만 또는 이전 자료 |

방재·대피 판단은 이 서비스 단독 결과가 아니라 기상청 공식 특보와 기관 지침을 우선해야 합니다.

## 구독 알림 시각

구독 생성과 로그인 계정의 알림 설정 변경은 `morningTime`, `afternoonTime`, `eveningTime`을 선택적으로 받습니다. 값은 `HH:mm` 형식이며 한국 시간(`Asia/Seoul`)으로 해석됩니다.

```json
{
  "morningEnabled": true,
  "morningTime": "07:05",
  "afternoonEnabled": false,
  "afternoonTime": "12:10",
  "eveningEnabled": true,
  "eveningTime": "18:20"
}
```

`PATCH /api/users/me/notifications`가 성공하면 저장된 시각과 사용 여부가 함께 반환됩니다. 매분 예약 시각부터 5분 뒤까지의 미처리 건을 확인합니다. 렌더링 이후 발송 직전 구독·일시정지·수신 정보·설정 시각을 검사하고 같은 사용자·시간대·한국 날짜에 한 번만 발송 권한을 확보합니다. 이미 전달됐을 수 있는 SMTP 실패는 재전송하지 않습니다.

`GET /api/users/me/delivery`는 로그인한 계정의 구독만 조회하며, 다음 정기 메일 예정시각(`nextScheduledAt`, ISO 8601, `+09:00`), 시간대(`Asia/Seoul`), 최근 발송 시도 5건의 시각·성공 여부·위치를 반환합니다. 원문 이메일이나 내부 발송 오류 문구는 응답에 포함하지 않고 `Cache-Control: no-store`를 적용합니다. 스마트 위험 알림은 조건부로 발송되므로 다음 정기 메일 예정시각에 포함하지 않습니다.

전달 이력의 `SUCCESS`는 SMTP 서버의 인수, `FAILED`는 확인된 실패, `UNKNOWN`은 전송 결과 미확인입니다. 발송 요청 수락과 실제 사서함 도착은 다릅니다.

- `PATCH /api/users/me/pause?paused=true`로 일시정지하고 `false`로 정지된 수신만 다시 시작합니다. `DELETE /api/users/me/subscription`으로 해지한 구독은 일시정지 해제로 되살리지 않습니다.
- 이전 `PATCH /api/users/resubscribe`도 로그인한 본인의 일시정지 주소만 재개합니다. 해지했다면 주소 인증과 동의가 포함된 구독 절차를 다시 거쳐야 합니다.
- `DELETE /api/users/me/data`는 로그인한 소유자의 구독·발송 이력·인증 기록을 삭제합니다. 수신 메일 해지 링크의 GET은 확인 창만 열고 POST로 처리합니다.

## 로그인 이메일 소유권 인증

운영 환경에서는 Coders 인증 게이트웨이가 전달하는 `X-Coders-User` UUID를 구독 소유자로 사용합니다. 게이트웨이는 원문 계정 이메일을 애플리케이션에 전달하지 않으므로, 구독 화면에서 이메일 소유권 인증을 한 번 완료해야 합니다.

1. 로그인 상태에서 `POST /api/users/email-verification/request`를 호출합니다.

   ```json
   { "email": "me@example.com" }
   ```

   응답은 인증 대상 이메일과 만료시각을 반환합니다. `expiresAtKst`에 `+09:00` 오프셋을 포함합니다. 메일에는 링크 대신 6자리 숫자만 표시됩니다. 같은 로그인 계정은 보안을 위해 30초에 한 번만 재전송할 수 있습니다.

2. 메일의 6자리 번호를 화면에 입력하고 `POST /api/users/email-verification/confirm`을 15분 안에 호출합니다.

   ```json
   { "email": "me@example.com", "code": "042731" }
   ```

   번호가 일치하면 `200 OK`와 함께 인증 완료 메시지를 반환합니다. 틀린 번호는 `400 INVALID_REQUEST`로 거절하며, 한 챌린지에서 5회 틀리면 새 번호를 요청해야 합니다. 새 번호를 요청하면 이전 번호는 즉시 무효화됩니다. 30초 안에 재전송하면 `429 VERIFICATION_COOLDOWN`과 남은 대기 초를 담은 `Retry-After` 헤더를 반환합니다.

3. 같은 6자리 번호를 `POST /api/users/subscribe`의 `verificationCode`로 전달합니다.

   ```json
   {
     "email": "me@example.com",
     "verificationCode": "042731",
     "name": "날씨 구독",
     "locationName": "서울특별시 중구",
     "nx": 60,
     "ny": 127,
     "privacyConsent": true
   }
   ```

운영 구독 요청은 `email`과 `verificationCode`를 정확히 한 개씩 요구하고, 인증 챌린지의 이메일과 요청 이메일이 다르면 거부합니다. 인증번호는 서버에 SHA-256 해시로만 저장하고 구독에 사용하면 즉시 재사용을 차단합니다. 만료 또는 사용 후 재전송 제한이 지난 요청은 10분 주기의 정리 대상입니다. 이메일 인증 챌린지에는 `ownerId`가 함께 저장되므로 다른 로그인 계정이 번호를 재사용할 수 없습니다. 이미 발송된 구버전 링크를 처리하기 위해 `GET /api/users/email-verification/confirm?token=...`과 `verificationToken`은 호환 기간 동안만 유지합니다.

새 번호의 해시는 `ownerId`·정규화한 이메일·6자리 번호를 함께 포함합니다. 확인과 구독 소비는 해당 소유자·이메일의 챌린지를 조회한 뒤 번호를 비교하며, 전역 코드 해시 검색을 하지 않습니다. 서로 다른 계정이 우연히 동일한 6자리 번호를 받아도 서로의 챌린지를 승인할 수 없습니다. 개발 모드의 익명 소유자도 요청과 구독 소비에서 같은 정규화 이메일 기반 소유자를 사용합니다. 이미 발급된 구버전 번호의 호환 비교도 계정·이메일 범위 및 기존 만료·시도횟수 제한을 유지합니다. 구버전 GET 링크 경로에 6자리 번호를 넣어서 인증하는 것은 허용하지 않습니다.

### 신청 중 새로고침

`GET /api/users/me/verification`은 로그인한 소유자의 미사용·미만료 요청만 조회한다. 인증할 주소와 만료 시각을 반환하고 번호·해시·소유자 식별자를 반환하지 않는다. 요청이 없거나 입력 제한에 도달했으면 204다. `DELETE /api/users/me/verification`은 신청 전 인증 요청을 삭제한다. 두 작업 모두 로그인과 소유자 구분이 필수다. 조회만으로 메일을 보내거나 인증·구독이 완료되지 않는다.

## 로컬 검증 체크리스트

```powershell
.\gradlew.bat clean test bootJar --no-daemon
node scripts/test-weather-letter.cjs
node scripts/test-weather-state.cjs
```

- [ ] 정상 0값과 `null`·`"-"`·자료 없음의 구별 및 `-1`·`UNAVAILABLE` 추천 제외
- [ ] UTC 실행 환경의 KST 자정, 지난 분 제외, 같은 날짜의 예보 결합
- [ ] 빠른 지역/날짜 변경, 늦은 성공·실패·finally, 개별 공급자 실패와 플래너 지연 조회
- [ ] 소유자·이메일·번호가 서로 다른 인증, 같은 번호를 받은 여러 계정, 구버전 코드 호환
- [ ] 메일의 HTML·일반 텍스트 대체본문과 날짜별 문구, 긴 주소·비·밤·누락·부분 실패 검사본
- [ ] `360×800`·`390×844`·`768×1024`·`1440×900` 렌더와 실제 API 흐름·키보드·콘솔 확인

Node 스크립트는 실제 편집 함수와 브라우저 조회 함수를 네트워크 없이 검사합니다. 실제 브라우저·메일 수신 클라이언트·운영 배포 검증을 대체하지 않습니다. 완료 여부와 결과는 별도 검증 기록으로 확인해야 합니다.
