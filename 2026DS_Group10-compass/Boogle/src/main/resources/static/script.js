// ===== 取得 HTML 元素 =====
const form = document.getElementById("searchForm");
const searchInput = document.getElementById("searchInput");
const searchButton = document.getElementById("searchButton");
const statusText = document.getElementById("status");
const suggestionsBox = document.getElementById("suggestions");
const toolbar = document.getElementById("toolbar");
const filtersBox = document.getElementById("filters");
const resultsContainer = document.getElementById("results");
const needle = document.getElementById("needle");

// ===== 畫面狀態 =====
let compassList = [];    // Compass JP 重新排名後的結果
let originalList = [];   // 原始搜尋（只用你輸入的原詞）的順序
let currentView = "ranked";   // ranked | original | compare
let tierFilter = null;   // null 代表全部，否則 1~4

const CATEGORY_LABEL = { query: "", japan: "", theme: "", authority: "🏛 ", negative: "扣分：" };


// ===== 小工具 =====
function el(tag, className, text) {
    const node = document.createElement(tag);
    if (className) node.className = className;
    if (text !== undefined) node.textContent = text;
    return node;
}

function hostOf(url) {
    try {
        return new URL(url).hostname.replace(/^www\./, "");
    } catch (e) {
        return url;
    }
}

// 目前這個檢視方式使用的清單（「原始搜尋順序」用原始清單，其餘用 Compass JP 清單）
function listForView() {
    return currentView === "original" ? originalList : compassList;
}

function applyFilter(list) {
    return tierFilter === null ? list : list.filter(r => r.tier === tierFilter);
}


// ===== 建立畫面元件 =====
// Compass JP 清單中：這筆相對於原始搜尋的名次變化
function moveText(r) {
    if (r.originalRank === 0) {
        return { text: "★ 新發現：原始搜尋沒有出現", cls: "new" };
    }
    const diff = r.originalRank - r.rank;
    if (diff > 0) return { text: "▲ 升 " + diff + " 名（原始第 " + r.originalRank + " 名）", cls: "up" };
    if (diff < 0) return { text: "▼ 降 " + (-diff) + " 名（原始第 " + r.originalRank + " 名）", cls: "down" };
    return { text: "與原始順序相同（第 " + r.originalRank + " 名）", cls: "" };
}

// 原始搜尋清單中：這筆在 Compass JP 排名裡的下場
function compassText(r) {
    if (r.rank === 0) {
        return { text: "Compass JP 已過濾（沒有日本相關證據）", cls: "down" };
    }
    return { text: "Compass JP 排名第 " + r.rank + " 名", cls: r.rank < r.originalRank ? "up" : "" };
}

function createChips(keywords) {
    const chips = el("div", "chips");
    keywords.slice(0, 8).forEach(k => {
        const prefix = CATEGORY_LABEL[k.category] || "";
        const label = k.category === "authority"
            ? prefix + k.name
            : prefix + k.name + " ×" + k.count;
        chips.appendChild(el("span", "chip " + k.category, label));
    });
    return chips;
}

function createSubpagesBox(r) {
    const details = el("details", "subpages-box");
    const summaryText = "🌳 WebTree 子網頁分析（已爬 " + r.subpageCount + " 頁，加權 +" + r.subpageScore + " 分）";
    details.appendChild(el("summary", "", summaryText));

    const ul = el("ul", "subpage-list");
    r.subpages.forEach(sp => {
        const li = el("li");
        const a = el("a", "", sp.title || sp.url);
        a.href = sp.url;
        a.target = "_blank";
        a.rel = "noopener noreferrer";
        li.appendChild(a);
        li.appendChild(el("span", "subpage-score", "（子頁得分 " + sp.score + "）"));
        ul.appendChild(li);
    });
    details.appendChild(ul);
    return details;
}

function createCard(r, displayRank, mode) {
    const card = el("article", "card t" + r.tier);
    card.appendChild(el("div", "card-rank", String(displayRank)));

    const body = el("div", "card-body");

    const head = el("div", "card-head");
    head.appendChild(el("span", "badge t" + r.tier, r.tierLabel));
    if (r.official) {
        head.appendChild(el("span", "badge official", "🏛 官方網站"));
    }
    const scoreLabel = r.subpageScore > 0
        ? "分數 " + r.score + "（本頁 " + r.ownScore + " + 子網頁 " + r.subpageScore + "）"
        : "分數 " + r.score;
    head.appendChild(el("span", "score", scoreLabel));
    const m = mode === "ranked" ? moveText(r) : compassText(r);
    head.appendChild(el("span", "move " + m.cls, m.text));
    body.appendChild(head);

    const title = el("h3", "card-title");
    const link = el("a", "", r.title);
    link.href = r.url;
    link.target = "_blank";
    link.rel = "noopener noreferrer";
    title.appendChild(link);
    body.appendChild(title);

    body.appendChild(el("p", "card-url", hostOf(r.url)));
    body.appendChild(el("p", "card-snippet", r.snippet));

    if (r.keywords && r.keywords.length > 0) {
        body.appendChild(createChips(r.keywords));
    }

    if (r.subpageCount > 0 && r.subpages && r.subpages.length > 0) {
        body.appendChild(createSubpagesBox(r));
    }

    card.appendChild(body);
    return card;
}

function createMini(r, displayRank, which) {
    const li = el("li", "mini t" + r.tier);
    li.appendChild(el("div", "mini-rank", String(displayRank)));

    const body = el("div");
    const link = el("a", "", r.title);
    link.href = r.url;
    link.target = "_blank";
    link.rel = "noopener noreferrer";
    body.appendChild(link);

    const officialTag = r.official ? "　🏛 官方" : "";
    const meta = which === "ranked"
        ? r.tierLabel + officialTag + "　" + moveText(r).text
        : r.tierLabel + officialTag + "　" + compassText(r).text;
    body.appendChild(el("div", "mini-meta", hostOf(r.url) + "　" + meta));

    li.appendChild(body);
    return li;
}


// ===== 畫面繪製 =====
function renderSuggestions(suggestions) {
    if (!suggestionsBox) return;
    suggestionsBox.replaceChildren();

    if (!suggestions || suggestions.length === 0) {
        suggestionsBox.hidden = true;
        return;
    }

    suggestionsBox.appendChild(el("span", "suggestions-label", "💡 相關自然景點推薦（LCS）："));
    suggestions.forEach(item => {
        const btn = el("button", "suggestion-btn", item);
        btn.type = "button";
        btn.addEventListener("click", () => {
            searchInput.value = item;
            searchWeb();
        });
        suggestionsBox.appendChild(btn);
    });
    suggestionsBox.hidden = false;
}

function renderFilters() {
    filtersBox.replaceChildren();

    for (let tier = 1; tier <= 4; tier++) {
        const count = listForView().filter(r => r.tier === tier).length;
        const btn = el("button", "filter t" + tier, "Tier " + tier + "（" + count + "）");
        btn.type = "button";
        btn.disabled = count === 0;
        btn.setAttribute("aria-pressed", String(tierFilter === tier));
        btn.addEventListener("click", () => {
            tierFilter = tierFilter === tier ? null : tier;
            renderFilters();
            renderResults();
        });
        filtersBox.appendChild(btn);
    }
}

function renderResults() {
    resultsContainer.replaceChildren();

    if (currentView === "compare") {
        const wrap = el("div", "compare");

        const left = el("div", "compare-col");
        left.appendChild(el("h2", "", "原始搜尋順序（Tavily，只搜你輸入的詞）"));
        const leftList = el("ol");
        applyFilter(originalList).forEach(r => leftList.appendChild(createMini(r, r.originalRank, "original")));
        left.appendChild(leftList);

        const right = el("div", "compare-col");
        right.appendChild(el("h2", "", "Compass JP 排名"));
        const rightList = el("ol");
        applyFilter(compassList).forEach(r => rightList.appendChild(createMini(r, r.rank, "ranked")));
        right.appendChild(rightList);

        wrap.appendChild(left);
        wrap.appendChild(right);
        resultsContainer.appendChild(wrap);
        return;
    }

    const list = applyFilter(listForView());
    if (list.length === 0) {
        resultsContainer.appendChild(el("p", "", "這個層級沒有結果。"));
        return;
    }

    if (currentView === "ranked") {
        list.forEach(r => resultsContainer.appendChild(createCard(r, r.rank, "ranked")));
    } else {
        list.forEach(r => resultsContainer.appendChild(createCard(r, r.originalRank, "original")));
    }
}

function setView(view) {
    currentView = view;
    document.querySelectorAll(".view-tab").forEach(tab => {
        const active = tab.dataset.view === view;
        tab.classList.toggle("active", active);
        tab.setAttribute("aria-selected", String(active));
    });
    renderFilters();
    renderResults();
}

// 指針轉向：搜尋中旋轉，完成後停在指向第一名的方向
function spinNeedle(on) {
    needle.classList.toggle("searching", on);
}


// ===== 執行搜尋 =====
async function searchWeb() {

    const query = searchInput.value.trim();

    if (query === "") {
        statusText.className = "";
        statusText.textContent = "請輸入搜尋關鍵字。";
        renderSuggestions([]);
        return;
    }

    statusText.className = "";
    statusText.textContent = "並行搜尋並分析網頁與子網頁中，請稍候…";
    renderSuggestions([]);
    toolbar.hidden = true;
    resultsContainer.replaceChildren();
    searchButton.disabled = true;
    spinNeedle(true);

    try {
        const response = await fetch("/api/search?query=" + encodeURIComponent(query));

        let data;
        try {
            data = await response.json();
        } catch (e) {
            throw new Error("伺服器回應格式錯誤。");
        }

        if (!response.ok || !data.success) {
            throw new Error(data.message || "搜尋失敗。");
        }

        compassList = data.results || [];
        originalList = data.original || [];
        tierFilter = null;

        renderSuggestions(data.suggestions || []);

        if (compassList.length === 0 && originalList.length === 0) {
            statusText.textContent = "找不到「" + query + "」的相關結果，換個關鍵字或點上方推薦詞試試。";
            return;
        }

        const top = compassList.filter(r => r.tier === 1).length;
        const sec = data.elapsedMs !== undefined ? "，耗時 " + (data.elapsedMs / 1000).toFixed(2) + " 秒" : "";
        statusText.textContent =
            "「" + query + "」：原始搜尋 " + data.originalTotal + " 筆；Compass JP 排名 " + data.total +
            " 筆（Tier 1 有 " + top + " 筆，其中 " + data.newCount + " 筆是原始搜尋沒有找到的" + sec + "）。";

        toolbar.hidden = false;
        setView(currentView);

    } catch (error) {
        statusText.className = "error";
        statusText.textContent = "搜尋失敗：" + error.message;

    } finally {
        searchButton.disabled = false;
        spinNeedle(false);
    }
}


// ===== 事件 =====
form.addEventListener("submit", function (event) {
    event.preventDefault();
    searchWeb();
});

document.querySelectorAll(".example").forEach(btn => {
    btn.addEventListener("click", () => {
        searchInput.value = btn.dataset.q;
        searchWeb();
    });
});

document.querySelectorAll(".view-tab").forEach(tab => {
    tab.addEventListener("click", () => setView(tab.dataset.view));
});
