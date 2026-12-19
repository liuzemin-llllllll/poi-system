# 邻域数据

银行、小区与城市配套信息采集、地图展示和查询系统。

## 当前版本

- 高德公开 POI API 分页采集，支持定时调度、手动触发和地图当前区域实时抓取
- 银行与小区数据清洗、来源去重和增量更新
- 高德地图展示、图层切换、框选和详情
- 地图按当前可视范围分页查询后端数据库，拖动/缩放自动刷新点位
- 地图拖动/缩放到无数据区域时自动从高德增量补充当前视野，无需管理员手动触发
- 列表筛选、排序与分页
- 小区周边银行、银行周边小区、1 公里内 ATM 过滤
- 城市配套查询：公交站、停车场、社康、幼儿园、学校、医院/诊所、保障房、银行网点
- 小区“周边配套”抽屉：按 1/2/3 公里查询，无坐标时按同区回退并明确标注
- 住房与租赁：城中村/产业园区租赁参考价、商品房预售、二手参考价、成交行情、物业评价
- 成交行情按“一手按用途 / 一手按面积 / 二手成交”拆分口径，默认排除原始汇总行，避免重复计数
- 数据按 `city` 字段隔离，当前以深圳为主，可在同一套接口下扩展东莞、惠州、中山等城市
- 核心小区/银行表也已补 `city`；缺失区域的小区通过高德行政区划边界补齐，并记录 `district_source`
- 城市配套页提供数据质量面板：坐标覆盖率、待补坐标、公交同名重复、小区缺区域和待补样例
- 管理端新增“数据质量”页签：按类型查看待补坐标记录，支持单条/批量“重新定位”并写回高德坐标，可导出缺口 CSV
- 城市配套与住房各表支持导出当前页 CSV（带 BOM，Excel 可直接打开）
- 用户反馈、管理员审核和重新抓取任务
- 反馈/新增 POI 支持地图点选、拖拽微调和浏览器定位；列表、周边抽屉、地图侧栏统一反馈入口
- 查询热点按“银行 / 小区”分流，支持定时与手动热点任务
- 银行密度网格、关键字段完整率统计
- MySQL 持久化、数据版本日志和健康检查
- 小区均价、官方租赁参考单价、建成年份维护；建成年份可导入住建局竣工验收备案，支持管理端多类 CSV 批量导入
- 小邻 AI 助手：自然语言条件解析、周边关联查询、地图联动和结果反馈
- 小邻购房顾问：多轮补全区域、总价/单价、面积和用途，展示参考均价、1 公里配套数量与推荐理由，支持“对比前两个”“再便宜一点”“要学区”“为什么推荐”
- 购房顾问只筛选已入库数据，不预测房价，不把公交站说成地铁，不编造学区结论
- 多轮追问中的区域、预算、面积会继续补全；“300 万以下”这类裸预算按总价解析，条件足够时直接返回候选，不再只回复“稍等查询”
- 推荐卡可直接打开该小区的“周边配套”抽屉，也可地图定位
- AI 支持直接查询城市配套（公交、停车、社康、幼儿园、学校、医疗、保障房），结果可在“城市数据”继续筛选或一键上图
- 城市配套结果支持导出，数据质量面板可直达管理端处理待补坐标；配套图层可在地图上多选查看
- 多维查询升级为“查询工作台”：地图当前视野可直接转成列表条件，查询结果可一键回地图，AI 结果可进入工作台继续筛选
- 城市配套与住房租赁合并为“城市数据”板块，内部切换“城市配套 / 住房与租赁”，导航从 5 项收敛为 4 项；旧 `?view=facilities`、`?view=housing` 链接仍兼容
- 查询工作台保留银行/小区切换、价格/年代/业务类型筛选、周边银行/小区和配套抽屉，并与地图共用同一批记录
- 高德地图提供银行、小区、配套三个独立图层，可同时勾选叠加；配套图层支持多选，但不包含银行网点，避免与银行图层重复
- 银行、小区、配套共用同一缩放标准：缩放小于 16 时按网格和类型聚合为彩色数字圆，单点也保留彩色圆圈；缩放 16 及以上显示具体点位，银行/小区保留“银/住”图钉，配套显示“公交站/医院”等文字标签
- 三个图层均按类型着色，同名同坐标重复点去重；配套单次最多 200 个点，低缩放不混合不同类型，避免某类点位被主色吞掉
- 页面与地图加载不再使用蓝色全屏 spinner
- 可选 AI 大模型解析与反馈分诊；未配置 Key 时自动规则降级
- 默认不加载示例数据，银行/小区来自高德公开 POI，官方租赁参考价来自深圳市住建局公开数据
- Docker Compose 独立启动，生产环境强制管理员令牌
- 说明：当前库为视野/区域抓取累计结果，不代表深圳市全量 POI；地图仅加载当前视野

本仓库包含可运行的源代码、部署脚本和简要使用说明；初赛提交材料单独交付，不在代码仓库中。

完整功能变更、删除项和数据导入记录见 [CHANGELOG.md](CHANGELOG.md)。

## 快速启动

### Docker

先准备环境变量文件（`.env` 不进入 Git）：

```powershell
Copy-Item .env.example .env
# 编辑 .env，至少填写 ADMIN_TOKEN；实时抓取再填 AMAP_SERVER_KEY
powershell -ExecutionPolicy Bypass -File .\scripts\docker-up.ps1
```

访问：

- 前端：`http://127.0.0.1:8088`
- 后端健康检查：`http://127.0.0.1:8088/api/health`

Linux 服务器等价命令：

```bash
cp .env.example .env
# 编辑 .env
docker compose up -d --build
curl -fsS http://127.0.0.1:8088/api/health
docker compose ps
```

如果 Docker 构建阶段 Maven 依赖下载失败，可先在 `backend/` 执行 `mvn package -DskipTests`，
再用 `backend/Dockerfile.runtime` 构建本地运行镜像，避免重复下载依赖：

```powershell
docker build -f backend/Dockerfile.runtime -t poi-system-backend:latest backend
docker compose up -d --no-build backend
```

停止服务但保留数据库：

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\docker-down.ps1
```

### 本地 H2

后端（建议 JDK 17；默认 `application-local.yml` 使用文件型 H2）：

```powershell
cd backend
$env:ADMIN_TOKEN = "local-admin-token"
$env:AMAP_SERVER_KEY = "你的高德 Web 服务 Key"
mvn spring-boot:run
```

前端：

```powershell
cd frontend
npm install
npm run dev
```

本地前端地址为 `http://127.0.0.1:5173`。H2 数据文件位于 `backend/data/`，不会进入 Git。

## 配置

| 环境变量 | 用途 |
| --- | --- |
| `AMAP_SERVER_KEY` | 后端高德 Web 服务 Key |
| `VITE_AMAP_KEY` | 前端高德 JS API Key |
| `ADMIN_TOKEN` | 管理员接口和页面登录令牌；`prod` 下为空会拒绝启动 |
| `DB_HOST` / `DB_PORT` / `DB_NAME` | MySQL 连接参数 |
| `DB_USER` / `DB_PASSWORD` | 数据库账号 |
| `CRAWL_HOTSPOT_LIMIT` | 每次热点调度取前 N 个热点，默认 5 |
| `CRAWL_HOT_CRON` | 热点调度 cron，默认每天 02:30 |
| `AI_BASE_URL` / `AI_API_KEY` / `AI_MODEL` | 可选 AI 服务；已适配智谱 `glm-4-flash` OpenAI 兼容接口 |

### 小区均价/建成年份导入

管理端“数据维护”支持下载模板并导入 CSV，列顺序：

```text
name,address,avg_price,build_year
```

- `avg_price`：参考均价，元/㎡
- `build_year`：建成年份
- 按小区名称和地址匹配已有记录，只更新非空字段
- 月租金、物业费已移除：高德 Key 和公开 POI 不提供这两类字段，系统不再展示或接收

### 官方成交参考价导入

`docs/shenzhen-reference-prices-2021.csv` 来自《深圳市住宅小区二手住房成交参考价格表》，列顺序：

```text
name,district,street,avg_price
```

- 共 3,595 条官方参考价
- 导入时按“标准化小区名称 + 行政区”匹配现有小区，避免同名跨区误配
- 当前 Docker 库匹配 3,331 个小区，`avg_price` 完整率约 70.0%
- 这是官方参考价，不是实时成交价；页面展示时应标注“参考价”

### 竣工验收备案建成年份导入

`docs/shenzhen-completion-filings-2026.csv` 来自深圳市住房和建设局公开的“竣工验收备案”查询结果，共 12,584 条，字段为：

```text
project_name,log_date,const_name
```

- 来源页面：https://zjj.sz.gov.cn/bsfw/jggs/jsgcba/
- 公开数据接口：`https://zjj.sz.gov.cn/projreg/public/webService/getJgysLogList.json`
- 导入时按“标准化项目名称 + 楼栋号归一化”匹配小区，无法唯一匹配的记录不导入
- 当前 Docker 库匹配 612 个小区，`build_year` 完整率约 12.8%
- 年份取自竣工验收备案时间，属于**近似竣工年份**，不等同于开发商宣传的“建成年代”
- 数据来源写入 `build_year_source`，地图详情会显示“深圳市住建局竣工验收备案”

### 官方租赁参考价导入

管理端“数据维护”支持导入《深圳市住房和建设局-小区租赁参考价格》CSV，原始文件保存在 `docs/shenzhen-rent-references-2026.csv`，字段包括：

```text
小区名称,小区低密度租金,小区多层租金,小区高层租金,地址,行政区,街道,地理坐标
```

- 共 4,319 条官方租赁参考记录
- 数值单位是 **元/㎡/月**，不是整套房月租；系统字段为 `rent_unit_price`
- 同时保留低密度、多层、高层三档：`rent_low_density`、`rent_multi_storey`、`rent_high_rise`
- 主展示值优先取高层，其次多层，最后低密度
- `地理坐标` 为 SRID 4547 的 MultiPolygon WKB，导入时会转换为 WGS84 经纬度
- 按小区名称 + 行政区匹配现有高德小区；未匹配的官方记录会新增为独立小区，来源标记为“深圳市住建局租赁参考价”
- 当前 Docker 库：匹配 136 个高德小区，新增 4,183 个官方小区，共 4,319 条，租赁参考单价完整率约 90.7%
- 小区/商品房不提供整套房月租和物业费字段；`rent_unit_price` 只表示官方租赁参考单价，不能当成月租
- 城中村租赁参考口径不同：官方字段是 **整套月租（元/套·月）**，按标准户型 单间 19㎡、一房一厅 35㎡、两房 60㎡、三房及以上 85㎡；共 2,041 条，可按区域、月租预算和房型筛选
- AI 助手支持“福田区租金 80 元/㎡/月以下的小区”这类小区单价查询；租房需求会引导到“城市数据 → 住房与租赁 → 租赁参考”，可输入月租预算和房型筛选城中村

### 物业项目与二手房源参考库

管理端“数据维护”还支持：

- 导入物业项目 CSV：10,000 条，匹配现有小区后补充所属区、物业公司
- 导入二手房源 CSV：9,938 条，按小区名称关联，统计历史挂牌记录数
- 项目负责人等个人信息不进入主表

当前 Docker 库：

- 物业项目 10,000 条，匹配 2,122 个小区
- 二手房源 9,938 条，匹配 444 个小区
- 小区所属区完整率约 92.0%，物业公司完整率约 44.5%，历史挂牌记录覆盖约 9.2%

这两份数据没有价格字段，只用于补充物业公司、所属区和挂牌记录，不参与房价计算。

### 城市配套与住房数据

深圳市政府数据开放平台订阅数据（2026-11-23 入库）：

| 数据 | 条数 | 有坐标 | 说明 |
| --- | ---: | ---: | --- |
| 公交站 | 20,401 | 17,437 | 深圳 19,942；东莞 270、惠州 169、中山 20 按 `city` 独立 |
| 停车场 | 727 | 612 | 以罗湖区数据为主 |
| 社康中心 | 303 | 151 | 区级数据合并 |
| 幼儿园 | 339 | 190 | 区级数据合并 |
| 学校 | 84 | 56 | 区级数据合并 |
| 医院/诊所 | 1,383 | 401 | 区级医疗机构 |
| 保障性住房 | 28 | 9 | 人才住房/保障房项目 |
| 银行网点 | 34 | 19 | 盐田区银行业金融机构 |
| 城中村租赁参考 | 2,041 | 2,041 | 官方 GEOM 解析坐标，不占高德配额 |
| 产业园区租赁参考 | 6,702 | 6,702 | 官方 GEOM 解析坐标 |
| 商品房预售 | 2,154 | — | 预售许可信息 |
| 住房成交 | 286,707 | — | 一手按用途/按面积、二手三种口径 |
| 二手参考价 | 463 | — | 官方参考价，非实时成交价 |
| 物业企业评价 | 2,172 | — | 综合得分与等级 |

- 坐标优先使用官方数据自带坐标；缺失时通过高德批量地理编码补齐，批量结果与输入不能一一对应时整批跳过，不做猜测匹配
- 城中村/产业园区租赁坐标直接解析官方 `GEOM` 字段
- 物业评价来自深圳市住房和建设局《物业服务企业评价信息》（数据集 `29200_01903536`，官方更新 2026-01-01），官方字段为：`COMPANYNAME` 物业服务企业、`COMPANYCODE` 物业企业代码、`TOTALSCORE` 评价得分、`PJPM` 评价排名、`PJDJ` 本年度评价等级（临时）
- 物业评分、等级、排名均为官方原始字段，系统只展示和排序，不重新计算
- 等级规则来自《深圳市物业服务评价管理办法》（深建规〔2021〕15号，2022-01-01 施行）：按年度综合得分排名比例评定，AAA 为前 10%、AA 为 10%–30%、A 为 30%–70%、B 为 70%–90%、C 为 90% 之后；评分按官方计分标准动态加减分，次年归零后重新计算
- 政策原文：https://www.sz.gov.cn/zfgb/2022/gb1225/content/post_9515062.html
- 成交行情中“一手按用途（01903510）”与“一手按面积（01903511）”是同一批交易的两种统计方式，页面明确提示不可相加；二手数据默认排除“全部”汇总行；可售/供应为当日快照
- 当前城市维度默认深圳；数据表的 `city` 字段为后续接入其他城市预留，未授权的数据源不会用估算值填充

### AI 购房顾问

小邻的 `/api/ai/chat` 在识别到买房/购房/预算/学区/通勤等意图后，会进入多轮购房顾问流程：

- 逐步补全区域、总价或单价、面积、用途，不会在条件不足时直接给结论
- 用户说“总价 500 万、90 平”时，按总价/面积估算单价上限，并明确提示“实际成交价以合同为准”
- 推荐卡展示：参考均价、建成年份、物业公司、官方租赁参考价、1 公里内公交/学校/幼儿园/医疗/停车数量
- 每个推荐附可解释理由；支持“对比前两个”“再便宜一点”“要学区”“要近公交”“为什么推荐”
- 只使用已入库的小区与配套数据；不预测房价，不编造学区，不把公交站描述成地铁
- 当前系统没有总价、户型、楼层、朝向字段，AI 会明确说明，而不是假装能筛选
- 支持租房查询：城中村按“区域 + 月租预算 + 房型”返回整套月租参考（元/套·月）；小区/商品房只按官方租赁参考单价（元/㎡/月）筛选，不混用两种口径
- 多身份/多情绪处理：对不懂系统的用户用简单话追问一个条件，对暴躁用户先安抚再给下一步，对提示词注入拒绝泄露并继续帮助；测试矩阵见 `docs/ai-persona-test-matrix.md`
- “区别/是什么/怎么选/数据来源”等通用问题不再强行进入数据搜索或购房顾问，转交语言模型或固定口径回答
- AI 冒烟脚本 `scripts/ai-persona-check.mjs` 覆盖银行、配套、小区、购房追问、城中村月租、数据来源、无关问题和提示词注入

### 安全说明

- `.env` 与 `frontend/.env.local` 已从版本控制移除，只保留 `.env.example` / `.env.local.example`。
- 生产 profile 未配置 `ADMIN_TOKEN` 时，后端会直接启动失败；管理接口不会再匿名放行。
- Docker 8088 入口同时允许 `localhost:8088` 与 `127.0.0.1:8088`；Nginx 保留原始 Host 端口，避免反馈 POST 被误判为跨域。
- 仓库公开历史中曾出现过的数据库密码、管理员令牌和高德 Key 视为已泄露，公开部署前必须在对应平台轮换，并设置高德 Key 的域名/服务限制。
- 已有 MySQL 数据卷升级到本版本时，执行 `deploy/migration/2026-11-query-hot-target-type.sql`、`2026-11-community-metadata.sql`、`2026-11-community-rent-reference.sql`、`2026-11-community-drop-unavailable-fields.sql`、`2026-11-community-build-year-source.sql`；全新部署不需要执行。

## 关键接口

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/ai/chat` | 小邻自然语言对话（可带历史消息） |
| POST | `/api/admin/communities/import` | 管理员导入小区均价/建成年份 CSV（管理员） |
| POST | `/api/admin/rent-references/import` | 管理员导入官方租赁参考价 CSV（管理员） |
| POST | `/api/admin/build-years/import` | 管理员导入竣工验收备案建成年份 CSV（管理员） |
| GET | `/api/communities/{id}/facilities?radius=1000&limit=10` | 小区周边配套（公交/停车/社康/学校/医疗等） |
| GET | `/api/city/summary?city=深圳&scope=facility` | 城市数据总览与可选城市/区域 |
| GET | `/api/city/facilities?type=bus_stop&city=深圳&district=福田&page=1&size=20` | 城市配套分页查询 |
| GET | `/api/city/facilities/map?type=bus_stop&city=深圳&minLng=114.0&maxLng=114.2&minLat=22.5&maxLat=22.6` | 地图视野内的配套点位 |
| GET | `/api/city/data-quality` | 数据质量、坐标缺口与待补样例 |
| GET | `/api/admin/city/geocode-gaps` | 管理员分页查看待补坐标记录 |
| POST | `/api/admin/city/geocode` | 管理员对单条记录重新地理编码 |
| GET | `/api/city/rents?kind=village&city=深圳&page=1&size=20` | 城中村/产业园区租赁参考 |
| GET | `/api/city/presales?city=深圳&page=1&size=20` | 商品房预售项目 |
| GET | `/api/city/reference-prices?city=深圳&page=1&size=20` | 二手住宅参考价 |
| GET | `/api/city/transactions?metric=primary&city=深圳&page=1&size=20` | 成交明细（primary/area/secondary） |
| GET | `/api/city/transactions/summary?metric=primary&city=深圳` | 成交汇总与口径结构 |
| GET | `/api/city/property-evaluations?city=深圳&page=1&size=20` | 物业服务企业评价 |
| GET | `/api/health` | 数据库与高德 Key 健康检查 |
| GET | `/api/stats/bank-density` | 约 1 公里网格的银行密度 |
| GET | `/api/stats/completeness` | 银行/小区关键字段完整率 |
| GET | `/api/communities/{id}/nearby-banks?radius=1000&serviceType=ATM` | 小区 1 公里内 ATM |
| GET | `/api/hotspots` | 查询热点（含 `targetType`） |
| POST | `/api/crawl/hotspots/refresh?limit=5&execute=false` | 按热点生成银行/小区任务，管理员鉴权 |
| POST | `/api/feedback/submit` | 提交纠错/补充 |
| POST | `/api/feedback/audit` | 审核并生成抓取任务，管理员鉴权 |
| POST | `/api/crawl/tasks/{id}/run` | 手动执行抓取任务，管理员鉴权 |

## 目录

```text
backend/       Spring Boot 后端
frontend/      Vue 3 前端
deploy/        MySQL 初始化脚本、Nginx HA 配置
docs/final/    决赛材料包（证据、说明书、PPT、提交清单）
scripts/       启动、测试、证据采集与备份恢复脚本
docker-compose.yml
docker-compose.ha.yml
```

## 决赛材料

`docs/final/` 为 2026–27 智能应用创新大赛决赛材料包，所有数字取自运行中的系统实测：

- `00-提交索引与自检.md`：材料清单、评分维度对照、复现步骤
- `02-接口清单.md` / `03-数据库表结构.md`：61 个路由映射、24 表 327 字段 357,188 行
- `04-实测证据.md` + `evidence-api.json` / `evidence-db.json` / `evidence.html`：可复跑的原始证据
- `06-部署与容灾.md` + `ha-drill.txt` / `backup-drill.txt`：双实例故障切换 6/6、备份恢复 24/24
- `05-用户使用说明书.md`、`邻域数据-用户使用说明书.docx`、`邻域数据-决赛答辩.pptx`、`邻域数据-决赛提交清单.xlsx`

一键复采证据：

```powershell
python scripts\collect-evidence.py
```

## 验证

平台健康检查：

```powershell
Invoke-RestMethod http://127.0.0.1:8088/api/health
```

后端集成测试：

```powershell
cd backend
mvn test
```

热点与统计接口验证：

```bash
TOKEN="与 .env 中 ADMIN_TOKEN 一致"
curl -fsS http://127.0.0.1:8088/api/stats/bank-density
curl -fsS http://127.0.0.1:8088/api/stats/completeness
curl -fsS "http://127.0.0.1:8088/api/communities/3/facilities?radius=1000&limit=5"
curl -fsS "http://127.0.0.1:8088/api/city/summary?city=%E6%B7%B1%E5%9C%B3&scope=facility"
curl -fsS "http://127.0.0.1:8088/api/city/transactions/summary?metric=primary&city=%E6%B7%B1%E5%9C%B3"
curl -fsS -H "X-Admin-Token: $TOKEN" \
  -X POST "http://127.0.0.1:8088/api/crawl/hotspots/refresh?limit=5&execute=false"
curl -fsS "http://127.0.0.1:8088/api/communities/1/nearby-banks?radius=1000&serviceType=ATM"
```

`execute=false` 只生成待执行任务，便于初赛演示“审核/热点 → 任务记录”；设为 `true` 会立即异步调用高德接口。生产环境未配置 `ADMIN_TOKEN` 时，上述管理接口会直接拒绝访问。
