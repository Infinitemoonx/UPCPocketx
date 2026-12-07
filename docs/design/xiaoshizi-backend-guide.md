# 小石子（失物招领 & 美食评价）后端开发与客户端对接指引

本文面向负责小石子后端、数据库与账号体系的团队成员，说明客户端全局认证架构、统一后端处理规范、数据库表结构与索引、REST API 契约以及 Android 端对接方式。

---

## 1. 模块定位与安全边界

小石子是 UPC Pocket 内置的校园 UGC 社区板块，由**一个全局账号认证模块**与**两个独立业务模块**组成：

| 模块 | Gradle 路径 | 插件入口 | 业务范围 |
| --- | --- | --- | --- |
| 全局社区认证 | `:core:xiaoshizi-auth` | `XiaoshiziAuthPlugin` (`xiaoshizi.auth`) | 统一注册、登录、昵称修改、退出登录与全局会话分发 |
| 失物招领 | `:feature:lostfound` | `LostFoundPlugin` (`lostfound`) | 寻物/招领图文瀑布流、点赞、状态流转（进行中/已找到）、删除；**登录后可发布/管理，不含评论功能** |
| 美食评价 | `:feature:foodreview` | `FoodReviewPlugin` (`foodreview`) | 两校区 5 餐厅 14 层 210 窗口目录与多级/全文索引、窗口评分/标签/评价、点赞、删除；**登录后可评价/管理** |

**核心隔离原则（必须遵守）：**
1. **与学校统一认证（CAS / `core:account`）完全解耦**：小石子账号由独立后端签发和管理，严禁读取、托管或传递学校统一认证密码、CAS Cookie 或学号凭证。
2. **与校方代理后端（`backend/`）隔离**：小石子属于社区 UGC 服务，不与 `backend/` 共享加密账密库或主密钥；若共用同一域名网关，需路由前缀隔离（如 `/api/xiaoshizi/v1/...`）并独立数据库。
3. **失物招领与美食评价后端处理完全对称一致**：
   - 两者均通过 `:core:xiaoshizi-auth` 获取统一社区用户身份（`XiaoshiziUser`），**均须登录后才能发布/发表评价与管理本人内容**；
   - 两者在客户端均采用对称的 Repository 契约（`LostFoundRepository` 与 `FoodReviewRepository`），与数据库/网络层解耦；
   - 两者在服务端均遵循同一套 JSON 响应信封、游标分页（`cursor` + `limit`）、`author_user_id` 归属鉴权（`403 FORBIDDEN`）、`moderation` 内容审核状态及限流策略。
4. **当前客户端临时状态**：
   - `:core:xiaoshizi-auth` 当前使用纯内存实现 `InMemoryXiaoshiziAuthRepository`，不建本地用户表；
   - `:feature:foodreview` 当前使用纯内存实现 `InMemoryFoodReviewRepository`；
   - `:feature:lostfound` 当前保留本机 Room 离线图文缓存 `LocalLostFoundRepository`（`upcpocket-lostfound.db` 仅存推文表，已移除用户表），待后端就绪后与美食评价一并切换至远端实现。

---

## 2. 统一用户注册、登录与鉴权方案

失物招领与美食评价共用同一套**小石子社区账号体系**（`xsz_users`），在「小石子」顶部统一入口一次登录即可在两个模块发帖、写评价、点赞和管理本人内容。

### 2.1 密码与令牌规范
- **密码存储**：后端仅存不可逆哈希，推荐使用 **Argon2id**（或 BCrypt cost ≥ 12）；严禁明文或可逆加密存储密码。
- **令牌机制**：
  - `accessToken`：短生命周期 JWT（建议 15–30 分钟），HMAC-SHA256 或 EdDSA 签名，载荷仅包含 `sub`（`userId`）、`ver`（`tokenVersion`）、`iat`、`exp`。
  - `refreshToken`：高熵随机串（≥ 32 字节），服务端数据库仅存 **SHA-256 摘要**（`token_hash`），支持单设备轮换（Rotation）与失效撤销（建议有效期 30 天）。
- **账号字段校验规则（与客户端 `InMemoryXiaoshiziAuthRepository` 保持一致）**：
  - `username`：`^[a-z0-9_]{3,24}$`（统一转小写并去首尾空格，全局唯一）。
  - `password`：长度 `6..64` 位，禁止纯空白。
  - `nickname`：长度 `1..20` 个非空白字符；注册未填写时默认使用 `username`。

### 2.2 统一响应信封与错误码

所有接口统一使用 JSON（`Content-Type: application/json; charset=utf-8`）：

```json
// 成功
{
  "ok": true,
  "data": { ... },
  "requestId": "req_8f2a1c"
}

// 失败
{
  "ok": false,
  "error": {
    "code": "INVALID_CREDENTIALS",
    "message": "用户名或密码错误"
  },
  "requestId": "req_8f2a1c"
}
```

| HTTP 状态码 | `error.code` | 含义 |
| --- | --- | --- |
| `400` | `VALIDATION_ERROR` | 参数校验失败（用户名/密码格式、评分越界、字数超限等） |
| `401` | `UNAUTHORIZED` / `TOKEN_EXPIRED` | 未携带或无效 Access Token |
| `401` | `INVALID_CREDENTIALS` | 登录用户名或密码错误 |
| `403` | `FORBIDDEN` | 无权限操作他人推文或评价 |
| `404` | `NOT_FOUND` | 推文、评价或窗口不存在 |
| `409` | `USERNAME_TAKEN` | 注册时用户名已存在 |
| `429` | `RATE_LIMITED` | 触发限流 |

### 2.3 账号与认证 REST API

| 方法与路径 | 鉴权 | 请求体 / 说明 | 返回 `data` |
| --- | --- | --- | --- |
| `POST /api/xiaoshizi/v1/auth/register` | 无 | `{ "username", "password", "nickname?" }` | `{ "user", "accessToken", "refreshToken", "expiresInSec" }` |
| `POST /api/xiaoshizi/v1/auth/login` | 无 | `{ "username", "password" }` | 同上 |
| `POST /api/xiaoshizi/v1/auth/refresh` | 无 | `{ "refreshToken" }`（服务端校验摘要并轮换新 Refresh Token） | 同上 |
| `POST /api/xiaoshizi/v1/auth/logout` | Bearer | `{ "refreshToken?" }`（作废当前或全部刷新令牌） | `{ "loggedOut": true }` |
| `GET /api/xiaoshizi/v1/users/me` | Bearer | 读取当前用户信息 | `UserDto` |
| `PATCH /api/xiaoshizi/v1/users/me` | Bearer | `{ "nickname" }`（更新后推文与评价列表实时反映最新昵称） | 更新后的 `UserDto` |

`UserDto` 结构：
```json
{
  "id": "usr_01J...",
  "username": "xiaoshizi_01",
  "nickname": "热心同学",
  "createdAtMillis": 1765100000000
}
```

---

## 3. 数据库表结构设计（PostgreSQL 16 参考 DDL）

> 若团队选用 MySQL 8.0，可将 `JSONB` 替换为 `JSON`，其余表结构与索引完全等价。

### 3.1 统一用户与会话表

```sql
CREATE TABLE xsz_users (
    id              VARCHAR(36)  PRIMARY KEY,
    username        VARCHAR(24)  NOT NULL UNIQUE,
    nickname        VARCHAR(20)  NOT NULL,
    password_hash   TEXT         NOT NULL,
    token_version   INTEGER      NOT NULL DEFAULT 1,
    status          VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE', -- ACTIVE / SUSPENDED
    created_at_ms   BIGINT       NOT NULL,
    updated_at_ms   BIGINT       NOT NULL
);

CREATE TABLE xsz_refresh_tokens (
    id              VARCHAR(36)  PRIMARY KEY,
    user_id         VARCHAR(36)  NOT NULL REFERENCES xsz_users(id) ON DELETE CASCADE,
    token_hash      CHAR(64)     NOT NULL UNIQUE, -- SHA-256 hex
    expires_at_ms   BIGINT       NOT NULL,
    revoked_at_ms   BIGINT       NULL,
    created_at_ms   BIGINT       NOT NULL
);

CREATE INDEX idx_xsz_refresh_user ON xsz_refresh_tokens (user_id);
```

### 3.2 失物招领表（无评论表，与美食评价同源鉴权）

```sql
CREATE TABLE xsz_lost_found_posts (
    id              VARCHAR(36)  PRIMARY KEY,
    type            VARCHAR(16)  NOT NULL CHECK (type IN ('LOST', 'FOUND')),
    title           VARCHAR(40)  NOT NULL,
    description     VARCHAR(500) NOT NULL DEFAULT '',
    campus          VARCHAR(16)  NOT NULL CHECK (campus IN ('TANGDAOWAN', 'GUZHENKOU')),
    location        VARCHAR(40)  NOT NULL DEFAULT '',
    author_user_id  VARCHAR(36)  NOT NULL REFERENCES xsz_users(id),
    status          VARCHAR(16)  NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'RESOLVED')),
    moderation      VARCHAR(16)  NOT NULL DEFAULT 'VISIBLE' CHECK (moderation IN ('VISIBLE', 'HIDDEN')),
    like_count      INTEGER      NOT NULL DEFAULT 0,
    created_at_ms   BIGINT       NOT NULL,
    updated_at_ms   BIGINT       NOT NULL
);

CREATE INDEX idx_lf_posts_feed   ON xsz_lost_found_posts (moderation, created_at_ms DESC);
CREATE INDEX idx_lf_posts_filter ON xsz_lost_found_posts (moderation, campus, type, status, created_at_ms DESC);
CREATE INDEX idx_lf_posts_author ON xsz_lost_found_posts (author_user_id, created_at_ms DESC);

CREATE TABLE xsz_lost_found_images (
    id              VARCHAR(36)  PRIMARY KEY,
    post_id         VARCHAR(36)  NOT NULL REFERENCES xsz_lost_found_posts(id) ON DELETE CASCADE,
    sort_order      SMALLINT     NOT NULL,
    object_key      TEXT         NOT NULL, -- 对象存储路径
    width           INTEGER      NOT NULL,
    height          INTEGER      NOT NULL,
    UNIQUE (post_id, sort_order)
);

CREATE TABLE xsz_lost_found_likes (
    post_id         VARCHAR(36)  NOT NULL REFERENCES xsz_lost_found_posts(id) ON DELETE CASCADE,
    user_id         VARCHAR(36)  NOT NULL REFERENCES xsz_users(id) ON DELETE CASCADE,
    created_at_ms   BIGINT       NOT NULL,
    PRIMARY KEY (post_id, user_id)
);
```

### 3.3 美食评价目录与评价表

```sql
CREATE TABLE xsz_campuses (
    id              VARCHAR(16)  PRIMARY KEY, -- TANGDAOWAN / GUZHENKOU
    code            VARCHAR(8)   NOT NULL UNIQUE, -- tdw / gzk
    name            VARCHAR(32)  NOT NULL,
    short_name      VARCHAR(16)  NOT NULL,
    sort_order      SMALLINT     NOT NULL
);

CREATE TABLE xsz_canteens (
    id              VARCHAR(24)  PRIMARY KEY, -- tdw_hcy, tdw_yly, tdw_tdw, gzk_lsw, gzk_zsw
    campus_id       VARCHAR(16)  NOT NULL REFERENCES xsz_campuses(id),
    name            VARCHAR(32)  NOT NULL,
    short_code      VARCHAR(8)   NOT NULL UNIQUE, -- HCY / YLY / TDW / LSW / ZSW
    floor_count     SMALLINT     NOT NULL,
    aliases_json    JSONB        NOT NULL DEFAULT '[]',
    sort_order      SMALLINT     NOT NULL
);

CREATE TABLE xsz_stalls (
    id              VARCHAR(32)  PRIMARY KEY, -- 如 tdw_hcy_f1_w01
    campus_id       VARCHAR(16)  NOT NULL REFERENCES xsz_campuses(id),
    canteen_id      VARCHAR(24)  NOT NULL REFERENCES xsz_canteens(id),
    floor           SMALLINT     NOT NULL,
    window_number   SMALLINT     NOT NULL CHECK (window_number BETWEEN 1 AND 15),
    index_code      VARCHAR(16)  NOT NULL UNIQUE, -- 如 HCY-1-01
    custom_name     VARCHAR(32)  NULL,            -- 后续维护具体档口名时可填
    review_count    INTEGER      NOT NULL DEFAULT 0,
    rating_sum      INTEGER      NOT NULL DEFAULT 0, -- avg = rating_sum / review_count
    is_active       BOOLEAN      NOT NULL DEFAULT TRUE,
    UNIQUE (canteen_id, floor, window_number)
);

CREATE INDEX idx_stalls_browse ON xsz_stalls (canteen_id, floor, window_number);
CREATE INDEX idx_stalls_campus ON xsz_stalls (campus_id, canteen_id, floor);

CREATE TABLE xsz_food_reviews (
    id               VARCHAR(36)  PRIMARY KEY,
    stall_id         VARCHAR(32)  NOT NULL REFERENCES xsz_stalls(id),
    author_user_id   VARCHAR(36)  NOT NULL REFERENCES xsz_users(id),
    rating           SMALLINT     NOT NULL CHECK (rating BETWEEN 1 AND 5),
    content          VARCHAR(500) NOT NULL,
    recommended_dish VARCHAR(30)  NOT NULL DEFAULT '',
    tags_json        JSONB        NOT NULL DEFAULT '[]', -- 最多 4 个标签
    moderation       VARCHAR(16)  NOT NULL DEFAULT 'VISIBLE' CHECK (moderation IN ('VISIBLE', 'HIDDEN')),
    like_count       INTEGER      NOT NULL DEFAULT 0,
    created_at_ms    BIGINT       NOT NULL,
    updated_at_ms    BIGINT       NOT NULL
);

CREATE INDEX idx_food_reviews_stall_latest ON xsz_food_reviews (stall_id, moderation, created_at_ms DESC);
CREATE INDEX idx_food_reviews_stall_rating ON xsz_food_reviews (stall_id, moderation, rating DESC, created_at_ms DESC);
CREATE INDEX idx_food_reviews_stall_likes  ON xsz_food_reviews (stall_id, moderation, like_count DESC, created_at_ms DESC);
CREATE INDEX idx_food_reviews_author       ON xsz_food_reviews (author_user_id, created_at_ms DESC);

CREATE TABLE xsz_food_review_likes (
    review_id       VARCHAR(36)  NOT NULL REFERENCES xsz_food_reviews(id) ON DELETE CASCADE,
    user_id         VARCHAR(36)  NOT NULL REFERENCES xsz_users(id) ON DELETE CASCADE,
    created_at_ms   BIGINT       NOT NULL,
    PRIMARY KEY (review_id, user_id)
);
```

### 3.4 美食评价目录稳定 ID 与初始化种子（2 校区 5 餐厅 14 层 210 窗口）

客户端 `FoodReviewCatalog` 已固化以下 ID 与索引码规则，后端建库初始化时必须保持一致：

| 校区 (`campus_id`) | 餐厅 (`canteen_id`) | 餐厅名称 | 缩写 (`short_code`) | 楼层 (`floor_count`) | 窗口数 (`1..15`) | 窗口 ID 与 `index_code` 示例 |
| --- | --- | --- | --- | --- | --- | --- |
| `TANGDAOWAN` | `tdw_hcy` | 荟萃苑餐厅 | `HCY` | 3（一/二/三层） | 45 | `tdw_hcy_f1_w01` / `HCY-1-01` |
| `TANGDAOWAN` | `tdw_yly` | 玉兰苑餐厅 | `YLY` | 3（一/二/三层） | 45 | `tdw_yly_f2_w08` / `YLY-2-08` |
| `TANGDAOWAN` | `tdw_tdw` | 唐岛湾餐厅 | `TDW` | 2（一/二层） | 30 | `tdw_tdw_f2_w15` / `TDW-2-15` |
| `GUZHENKOU` | `gzk_lsw` | 灵山湾餐厅 | `LSW` | 3（一/二/三层） | 45 | `gzk_lsw_f3_w05` / `LSW-3-05` |
| `GUZHENKOU` | `gzk_zsw` | 珠山湾餐厅 | `ZSW` | 3（一/二/三层） | 45 | `gzk_zsw_f1_w12` / `ZSW-1-12` |

PostgreSQL 种子生成示例：

```sql
INSERT INTO xsz_campuses (id, code, name, short_name, sort_order) VALUES
('TANGDAOWAN', 'tdw', '唐岛湾校区', '唐岛湾', 1),
('GUZHENKOU',  'gzk', '古镇口校区', '古镇口', 2);

INSERT INTO xsz_canteens (id, campus_id, name, short_code, floor_count, aliases_json, sort_order) VALUES
('tdw_hcy', 'TANGDAOWAN', '荟萃苑餐厅', 'HCY', 3, '["荟萃苑","荟萃","hcy"]', 1),
('tdw_yly', 'TANGDAOWAN', '玉兰苑餐厅', 'YLY', 3, '["玉兰苑","玉兰","yly"]', 2),
('tdw_tdw', 'TANGDAOWAN', '唐岛湾餐厅', 'TDW', 2, '["唐岛湾餐厅","唐岛湾","tdw"]', 3),
('gzk_lsw', 'GUZHENKOU',  '灵山湾餐厅', 'LSW', 3, '["灵山湾","灵山","lsw"]', 4),
('gzk_zsw', 'GUZHENKOU',  '珠山湾餐厅', 'ZSW', 3, '["珠山湾","珠山","zsw"]', 5);

INSERT INTO xsz_stalls (id, campus_id, canteen_id, floor, window_number, index_code)
SELECT
    c.id || '_f' || f.floor || '_w' || LPAD(w.win::text, 2, '0'),
    c.campus_id,
    c.id,
    f.floor,
    w.win,
    c.short_code || '-' || f.floor || '-' || LPAD(w.win::text, 2, '0')
FROM xsz_canteens c
CROSS JOIN LATERAL generate_series(1, c.floor_count) AS f(floor)
CROSS JOIN generate_series(1, 15) AS w(win);
```

---

## 4. 业务 REST API 契约（失物招领 & 美食评价统一规范）

两个业务模块共用以下规范：
- **匿名只读、写操作强鉴权**：列表与详情读取允许匿名（登录态附带 `isLiked`、`authorUserId` 归属比对）；**发布、改状态、点赞、删除均要求有效 Bearer Token**。
- **昵称联查**：查询列表/详情时通过 `JOIN xsz_users u ON u.id = author_user_id` 返回最新 `authorNickname`，改昵称后无需批量回刷历史表。
- **游标分页**：统一使用 `cursor` + `limit`（默认 `20`，最大 `50`），响应返回 `{ "items": [...], "nextCursor": "..." }`。

### 4.1 失物招领 API（无评论接口）

| 方法与路径 | 鉴权 | 说明 |
| --- | --- | --- |
| `GET /api/xiaoshizi/v1/lostfound/posts` | 可选 Bearer | 瀑布流列表；支持 `campus`, `type`, `status`, `q`, `cursor`, `limit`；登录态返回 `isLiked` |
| `GET /api/xiaoshizi/v1/lostfound/posts/{postId}` | 可选 Bearer | 推文详情 |
| `POST /api/xiaoshizi/v1/lostfound/uploads/presign` | Bearer | 申请图片直传凭证（限制 MIME 为 `image/jpeg` / `image/png` / `image/webp`，单张 ≤ 5 MiB，单帖 ≤ 6 张） |
| `POST /api/xiaoshizi/v1/lostfound/posts` | Bearer | 发布推文 `{ type, title, description, campus, location, images[] }` |
| `PATCH /api/xiaoshizi/v1/lostfound/posts/{postId}/status` | Bearer（仅作者） | 更新状态 `{ status: "OPEN" | "RESOLVED" }` |
| `POST /api/xiaoshizi/v1/lostfound/posts/{postId}/like` | Bearer | 点赞切换（幂等写入 `xsz_lost_found_likes` 并返回最新 `likeCount`、`isLiked`） |
| `DELETE /api/xiaoshizi/v1/lostfound/posts/{postId}` | Bearer（仅作者） | 删除推文并异步清理关联对象存储图片 |

### 4.2 美食评价 API

| 方法与路径 | 鉴权 | 说明 |
| --- | --- | --- |
| `GET /api/xiaoshizi/v1/food/catalog` | 无（支持 ETag） | 返回两校区、餐厅、窗口目录（含各窗口 `customName`、`reviewCount`、`averageRating`、`topTags`）；客户端按 `ETag` / `catalogVersion` 增量刷新 |
| `GET /api/xiaoshizi/v1/food/stalls` | 无 | 按条件索引窗口；支持 `campus`, `canteenId`, `floor`, `windowNumber`, `q`（支持索引码/中文楼层窗口/菜品/标签检索）, `cursor`, `limit` |
| `GET /api/xiaoshizi/v1/food/stalls/{stallId}/reviews` | 可选 Bearer | 获取单窗口评价列表；支持 `sort=LATEST|HIGHEST_RATING|MOST_LIKED`, `cursor`, `limit` |
| `POST /api/xiaoshizi/v1/food/stalls/{stallId}/reviews` | Bearer | 提交评价 `{ rating: 1..5, content, recommendedDish?, tags[] }`；事务内同步原子更新 `xsz_stalls.review_count` 与 `rating_sum` |
| `POST /api/xiaoshizi/v1/food/reviews/{reviewId}/like` | Bearer | 点赞/有用切换（幂等写入 `xsz_food_review_likes` 并返回最新 `likeCount`、`isLiked`） |
| `DELETE /api/xiaoshizi/v1/food/reviews/{reviewId}` | Bearer（仅作者） | 删除评价并在同一事务内扣减 `review_count` 与 `rating_sum` |

---

## 5. Android 客户端对接指引

项目通过根 `build.gradle.kts` 的 `checkModuleBoundaries` 强制约束 **feature 之间不得相互依赖**。对接后端时按以下三个对称点直接替换实现，UI 层零改动：

1. **替换全局认证仓库（`:core:xiaoshizi-auth`）**：
   - 在 `:core:xiaoshizi-auth` 新增 `RemoteXiaoshiziAuthRepository : XiaoshiziAuthRepository`，对接 `/api/xiaoshizi/v1/auth/*` 与 `/users/me`。
   - Access Token 与 Refresh Token 使用 Android Keystore AES-GCM 保存在 `noBackupFilesDir`，与学校统一账号 `core:account` 完全隔离。
   - 替换 `AppGraph.xiaoshiziAuthRepository` 实例化即可同时生效于失物招领与美食评价。
2. **替换失物招领仓库（`:feature:lostfound`）**：
   - 新增 `RemoteLostFoundRepository : LostFoundRepository`，对接 `/api/xiaoshizi/v1/lostfound/*` 与图片预签名上传。
   - 在 `AppGraph.createLostFoundPlugin()` 中注入 `repository = RemoteLostFoundRepository(...)`。
3. **替换美食评价仓库（`:feature:foodreview`）**：
   - 新增 `RemoteFoodReviewRepository : FoodReviewRepository`，对接 `/api/xiaoshizi/v1/food/*`。
   - `FoodReviewCatalog` 的 210 个静态窗口继续作为冷启动离线骨架，`/food/catalog` 返回后合并 `customName` 与聚合评分。
   - 在 `AppGraph.createFoodReviewPlugin()` 中注入 `repository = RemoteFoodReviewRepository(...)`。
4. **验证与合规要求**：
   - 对接后需确保 `.\gradlew.bat checkModuleBoundaries` 保持通过；
   - 诊断日志不得记录用户名、Token、评价原文或失物招领自由文本。

---

## 6. 限流、内容安全与联调验收清单

- **限流建议**：注册/登录接口按 IP + 用户名做滑动窗口限流；发帖与写评价按 `user_id` 限制频率（如每分钟 ≤ 5 次）。
- **内容审核字段**：`xsz_lost_found_posts` 与 `xsz_food_reviews` 均预留 `moderation`（`VISIBLE` / `HIDDEN`），便于后续接入关键词过滤或人工下架。
- **联调验收项**：
  1. 注册 → 登录 → 刷新 Token → 改昵称 → 退出登录全链路通过；旧 Refresh Token 轮换后不可复用；昵称修改后失物招领与美食评价同步展示新昵称。
  2. 失物招领发布/筛选/点赞/标记已找到/删除（含未登录 `401` 与他人鉴权拦截 `403`）通过。
  3. 美食评价 `GET /food/catalog` 返回全部 2 校区 5 餐厅 14 层 210 窗口且 `index_code` 与客户端 `FoodReviewCatalog` 一致。
  4. 提交与删除评价（含未登录 `401` 与他人鉴权拦截 `403`）后，`xsz_stalls.review_count` 与 `rating_sum` 并发事务一致，无负值或漂移。
