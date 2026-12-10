
# 2026DS_Group10

Data Structures Group Project

Project: **Compass JP** — 日本自然景點偏好排序搜尋引擎
Language: Java 26 + Spring Boot 4.1.2（網頁前端為 HTML / CSS / JavaScript）

## 它在做什麼

使用者輸入關鍵字（例如「北海道 花海」），系統透過 Tavily Search API 取得網頁，
再用自己的 Ranker 依「關鍵字符合度、是否為日本、是否為自然旅遊內容」打分數，
並對其他國家（台灣、法國…）與其他類型（相機、博物館…）的內容扣分，
最後分成 Tier 1 ~ Tier 4 重新排序。網頁上可切換「原始搜尋順序」與「Compass JP 排名」，也可並排比較。

## 執行方式

1. 到 https://tavily.com 申請 API Key
2. 設定環境變數（不要把 Key 寫進程式碼或上傳到 GitHub）
   - macOS / Linux：`export TAVILY_API_KEY=你的key`
   - Windows PowerShell：`$env:TAVILY_API_KEY="你的key"`
3. 在 `Boogle/` 資料夾執行：`./mvnw spring-boot:run`（Windows：`mvnw.cmd spring-boot:run`）
4. 開啟瀏覽器：http://localhost:8080

## 專案結構（對應提案的 Class Diagram）

| 提案中的類別 | 實作位置 | 說明 |
| --- | --- | --- |
| UI / Mediator / ViewController | `static/`（index.html、script.js、style.css）＋ `SearchController` | 提案是 Swing，改為網頁；前端負責畫面，Controller 負責接收請求 |
| Facade | `command/Facade` | 依 signal 找到 Command 並執行 |
| AbstractCommand / SearchKeywordCommand | `command/` | Command Pattern，串起搜尋 → Tree → 排名 |
| SearchAgent / External Search API | `service/SearchAgent` | 呼叫 Tavily，轉成 Node |
| HTMLHandler | `service/HtmlHandler` | 清理網頁文字、擷取連結 |
| Node / Tree / Keyword / Tier | `model/` | 資料結構 |
| Ranker | `ranking/Ranker` | 計分、分 Tier、排序 |
| 固定背景關鍵字 | `ranking/KeywordDictionary` | 要調整排名結果，主要改這個檔案的詞表與權重 |

## 排名規則

- 分數 = Σ（關鍵字權重 × 出現次數）。標題出現 ×3、摘要 ×2、內文最多算 5 次；單一關鍵字上限 10。
- 權重：使用者搜尋詞 +4、日本相關 +3、自然旅遊相關 +2、其他國家 −3、其他類型 −2。
- Tier 1：符合全部搜尋詞 + 日本 + 自然旅遊；Tier 2：日本 + （自然旅遊或有符合搜尋詞）；
  Tier 3：其他分數為正；Tier 4：其餘，或扣分過多且沒有日本證據。
- 使用者自己搜尋的詞（例如搜「滑雪場」）不會被扣分。

## 測試

`./mvnw test`（`RankerTest` 以提案中的混淆案例驗證排序）
