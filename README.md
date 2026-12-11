# 레조나이트 방패 (Resonite Shield) – Fabric 1.20.1 + Create

충격을 흡수해 되튕기는 공명 금속으로 만든 원형 방패. 막고, 밀치고, 던지면 벽과 적 사이를 튕겨 다니다 손으로 돌아온다.

## 조작
| 조작 | 효과 |
|---|---|
| 우클릭 꾹 | 방어. 드는 즉시 막음(바닐라 5틱 지연 없음). 도끼에도 풀리지 않음. 막을 때 공명음 + 근접 공격자 밀어냄 |
| 방어 자세로 낙하 | 낙하 피해 85% 감소. 5블록 이상이면 착지 충격파(반경 3.5, 최대 14 피해 + 띄우기) |
| **R** (또는 방어 중 허공에 좌클릭) | 투척. 회전하며 날아가 블록에 반사(최대 5회), 첫 타 11 피해, 근처 적을 최대 4번 연쇄 타격(타마다 90%) 뒤 귀환 |
| 날아가는 중 **R** | 즉시 귀환. 돌아오는 길에 스치는 적도 6 피해 |
| 돌아올 때 우클릭을 누르고 있기 | 노딜레이 방어 캐치: 받는 그 틱부터 방어 상태 |
| **G** (또는 방어 중 가까운 적에게 좌클릭) | 쉴드 배시: 전방 3.2블록 70도, 6.5 피해 + 강한 넉백 + 0.8초 경직, 재사용 0.8초 |

### 조준 보조 (1.1.0)
방어 자세(우클릭)로 들고 있으면 화면에 표시된다. **H** 로 켜고 끈다.
- 청록 점선: 지금 던지면 날아갈 경로 (가장 많이 맞히는 방향이면 초록), 흰 마름모: 벽에 튕기는 곳
- 보라 고리와 숫자: 맞힐 적과 순서
- 금색 표적: 화면 가운데 ±36°×±15° 안에서 가장 많이 맞히는 조준 지점. 십자선을 맞추고 좌클릭하면 된다 (벽 너머로도 보임)
- 핫바 오른쪽 옆: 예상 적중 수 (1.1.2부터 화면 가운데에서 옮김)
- 던진 방패는 주민·떠돌이 상인·철/눈 골렘·알레이·갑옷 거치대를 맞히지 않는다 (1.1.2)
- 클라이언트는 몹이 누구를 노리는지 모르므로, 연쇄 예측은 적대적인 몹만 센다. 움직이는 적은 예측과 달라질 수 있다.

키는 설정 → 조작 → "레조나이트 방패"에서 바꿀 수 있다. 수치는 `ShieldConfig.java` 한 곳에 모여 있다.

## Create 레시피
| 단계 | 기계 | 입력 → 출력 |
|---|---|---|
| 1 | 분쇄 바퀴 (`create:crushing`) | 고대 잔해 → 레조나이트 원석 2 (+35% 1개, 경험치 조각 75%, 네더랙 25%) |
| 2 | 화로 / 용광로 | 원석 → 레조나이트 주괴 |
| 3 | 기계식 프레스 (`create:pressing`) | 주괴 → 레조나이트 판 |
| 4 | 기계식 조합기 (`create:mechanical_crafting`) 5x5 | 아래 패턴 → 레조나이트 방패 |

```
. S S S .
S L A L S
S A P A S
S L A L S
. S S S .
```
(`.` 은 빈칸)
S 레조나이트 판 12, L 가죽 4, A 자수정 조각 4, P 정밀 기계장치 1

Create 가 없으면 Create 레시피 3개는 조용히 빠진다(`fabric:load_conditions`).

## 빌드
- 윈도우: `BUILD.bat` 더블클릭 (JDK 17 이상 필요)
- 그 밖: `./gradlew build` → `build/libs/resonite_shield-1.1.6.jar`
- GitHub: 폴더째 올리면 `.github/workflows/build.yml` 이 jar 를 만들어 Artifacts 에 올린다
- playerAnimator 는 jar 안에 들어 있다. 설치할 것: Fabric API, Create Fabric(1.20.1), 이 jar

## 파일 지도
| 파일 | 내용 |
|---|---|
| `ResoniteShieldMod` | 메인 진입점, 등록 |
| `ShieldConfig` | 모든 수치 |
| `item/ResoniteShieldItem` | 방어(UseAction.BLOCK), 던진 상태 NBT, 자가 복구 |
| `entity/ResoniteShieldEntity` | 비행 물리: 선분 스윕, 반사 벡터, 연쇄 대상 탐색, 부메랑 귀환 |
| `logic/ShieldActions` | 투척/귀환/캐치/배시/착지 충격/방어 반발 |
| `network/ModPackets` | C2S 동작, S2C 모션·등 뒤 방패 동기화 |
| `mixin/LivingEntityMixin` | 즉시 방어, 낙하 경감, 막을 때 훅 |
| `mixin/PlayerEntityMixin` | 도끼에 방어 풀림 방지 |
| `client/ResoniteShieldClient` | 클라 진입점, 키, 방어 중 좌클릭 가로채기 |
| `logic/ShieldTrajectory` | 비행 예측 (서버 이동 규칙과 같은 계산) |
| `client/aim/AimAssist`, `AimAssistRenderer` | 최적 조준 탐색, 경로·표적·HUD 그리기 |
| `client/anim/FirstPersonFx`, `client/mixin/HeldItemRendererMixin` | 1인칭 배시·캐치 움직임 |
| `client/anim/ShieldAnimations` | playerAnimator 레이어(방어 1100 / 동작 1200) |
| `client/render/ShieldMesh` | 단면 회전(lathe)으로 만든 진짜 원형 3D 메시 + 손잡이·끈 |
| `client/render/EnergyRibbonRenderer` | 청록·보라 나선 리본 + 흰 심선 |
| `client/render/ModRenderLayers` | 가산 합성 렌더 레이어 (SRC_ALPHA, ONE) |
| `client/render/ResoniteShieldEntityRenderer` | 회전 비행 렌더 |
| `client/render/ResoniteShieldItemRenderer` | 손·인벤토리 렌더(builtin/entity) |
| `client/render/ShieldBackFeatureRenderer` | 손에 없을 때 등에 멘 모습 |
| `tools/gen_assets.py` | 텍스처·효과음·모션 JSON 생성기 |
| `tools/preview_mesh.py` | 메시 미리보기 그림 (게임 밖 자체 렌더러) |

## 확인하지 못한 것
이 프로젝트는 작성 환경에서 Fabric/Mojang 저장소에 접속할 수 없어 **컴파일과 게임 실행을 하지 못했다.** 자바 구문 검사와 JSON 검사만 통과했다.
처음 빌드에서 이름이 다른 메서드가 나오면 오류 줄을 알려 주면 된다. 게임 안에서 확인할 것: 손에 든 각도(바닐라 방패 표시 변환을 그대로 씀), 3인칭 모션, 리본 밝기, 효과음 크기, 밸런스.
