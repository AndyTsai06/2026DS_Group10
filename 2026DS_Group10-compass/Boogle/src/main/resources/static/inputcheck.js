// ===== 輸入防呆：偵測輸入法切錯、亂碼、亂打 =====
// 只在「按搜尋」時檢查，不會擋住範例按鈕。使用者可以選擇「仍然搜尋」。

// 標準注音鍵盤（大千式）：鍵盤按鍵 → 注音符號
const KEY_TO_ZHUYIN = {
    "1": "ㄅ", "2": "ㄉ", "3": "ˇ", "4": "ˋ", "5": "ㄓ", "6": "ˊ", "7": "˙", "8": "ㄚ", "9": "ㄞ", "0": "ㄢ", "-": "ㄦ",
    "q": "ㄆ", "w": "ㄊ", "e": "ㄍ", "r": "ㄐ", "t": "ㄔ", "y": "ㄗ", "u": "ㄧ", "i": "ㄛ", "o": "ㄟ", "p": "ㄣ",
    "a": "ㄇ", "s": "ㄋ", "d": "ㄎ", "f": "ㄑ", "g": "ㄕ", "h": "ㄘ", "j": "ㄨ", "k": "ㄜ", "l": "ㄠ", ";": "ㄤ",
    "z": "ㄈ", "x": "ㄌ", "c": "ㄏ", "v": "ㄒ", "b": "ㄖ", "n": "ㄙ", "m": "ㄩ", ",": "ㄝ", ".": "ㄡ", "/": "ㄥ"
};

const ZHUYIN_TO_KEY = {};
Object.keys(KEY_TO_ZHUYIN).forEach(key => { ZHUYIN_TO_KEY[KEY_TO_ZHUYIN[key]] = key; });

const TONE_DIGITS = "3467";                       // ˇ ˋ ˊ ˙
const ZHUYIN_CHAR = /[\u3105-\u312F\u02CA\u02C7\u02CB\u02D9]/;
const KEYBOARD_ROWS = ["qwertyuiop", "asdfghjkl", "zxcvbnm"];
// 鍵盤 4 連按（中排、下排與上排頭尾；排除 erty/trew 以免誤判 property、liberty、strew）
const SHORT_ROW_RUNS = [
    "qwer", "rewq", "uiop", "poiu",
    "asdf", "sdfg", "dfgh", "fghj", "ghjk", "hjkl",
    "fdsa", "gfds", "hgfd", "jhgf", "kjhg", "lkjh",
    "zxcv", "xcvb", "cvbn", "vbnm",
    "vcxz", "bvcx", "nbvc", "mnbv",
    "qazwsx", "zaqwsx", "wsxedc", "edcrfv", "plmokn", "oknijn"
];
// 英文與日文羅馬拼音幾乎不會出現的子音雙字母組合（用於偵測跨排隨機亂敲，例如 djhwruinvljd）
const RARE_BIGRAMS = new Set((
    "bq bw bx bz " +
    "cf cg cj cv cx cz " +
    "df dk dq dv dx " +
    "fb fc fd fg fh fj fk fm fp fq fv fw fx fz " +
    "gb gc gf gj gk gp gq gv gw gx gz " +
    "hb hc hd hf hg hj hk hp hq hv hx hz " +
    "jb jc jd jf jg jh jk jl jm jn jp jq jr js jt jv jw jx jz " +
    "kb kc kd kf kg kj km kp kq kv kx kz " +
    "lj lq lx " +
    "mg mj mk mq mv mw mx mz " +
    "nq nx " +
    "pg pj pk pq pv pw px pz " +
    "qb qc qd qf qg qh qj qk ql qm qn qp qq qr qs qt qv qw qx qy qz " +
    "rj rq rx " +
    "sj sq sv sx sz " +
    "tj tk tq tv tx " +
    "vb vc vd vf vg vh vj vk vl vm vn vp vq vr vs vt vv vw vx vz " +
    "wb wc wd wf wg wj wk wm wp wq wv wx wz " +
    "xb xd xf xg xh xj xk xl xm xn xq xr xs xv xw xx xz " +
    "yj yk yq yv yx " +
    "zb zc zd zf zg zj zk zm zp zq zr zs zt zv zw zx"
).split(" ").filter(pair => pair.length === 2));


// 英文、日文羅馬拼音與漢語拼音合法的「字首雙子音群」（排除 y，因 y 在此視為半母音）
const VALID_ONSETS = new Set((
    "bl br ch cl cr cz dr dw fj fl fr gh gl gr gn kh kn kr kw pf ph pl pr ps " +
    "rh sc sh sk sl sm sn sp sq st sw th tr ts tw wh wr zh"
).split(" "));
// 英文合法的「字尾雙子音群」（日文羅馬拼音字尾不會出現雙子音）
const VALID_CODAS = new Set((
    "bb bs bd ch ck cs ct dd ds ff fs ft gg gh gs hm hs ht ks " +
    "lb ld lf lk ll lm lp ls lt mb mm mn mp ms nc nd ng nk nn ns nt nx " +
    "ph pp ps pt rb rc rd rf rg rk rl rm rn rp rr rs rt rv " +
    "sh sk sm sp ss st th tm ts tt vs vd ws wd xt zz"
).split(" "));


// 注音符號 → 鍵盤按鍵（找出使用者原本想打的英文）
function zhuyinToKeys(text) {
    return Array.from(text).map(ch => ZHUYIN_TO_KEY[ch] || ch).join("");
}

// 鍵盤按鍵 → 注音符號（顯示使用者在英文模式下打的注音）
function keysToZhuyin(text) {
    return Array.from(text).map(ch => KEY_TO_ZHUYIN[ch] || ch).join("");
}

function countRareBigrams(letters) {
    let count = 0;
    for (let i = 0; i + 1 < letters.length; i++) {
        if (RARE_BIGRAMS.has(letters.substring(i, i + 2))) {
            count++;
        }
    }
    return count;
}

function looksLikeAlphaMash(lower) {
    if (!/^[a-z]+$/.test(lower) || lower.length < 4) {
        return false;
    }
    // 1. 鍵盤中排／下排或頭尾連續 4 鍵（例如 asdf、hjkl、qwer、zxcv）
    for (const run of SHORT_ROW_RUNS) {
        if (lower.includes(run)) {
            return true;
        }
    }
    if (lower.length < 5) {
        return false;
    }
    // 2. 沿著鍵盤同一排連續按 5 個鍵（例如 qwerty、yuiop）
    for (const row of KEYBOARD_ROWS) {
        const forward = row;
        const backward = Array.from(row).reverse().join("");
        for (const line of [forward, backward]) {
            for (let i = 0; i + 5 <= line.length; i++) {
                if (lower.includes(line.substring(i, i + 5))) {
                    return true;
                }
            }
        }
    }
    // 3. 5 個字母以上卻完全沒有母音（含 y），或連續 5 個純母音（例如 aeiou）
    if (!/[aeiouy]/.test(lower) || /[aeiou]{5,}/.test(lower)) {
        return true;
    }
    // 4. 連續 5 個以上子音（排除含 th/ch/sh/gh/ph/str/tch 等常見英文子音群的極少數真字）
    const consonantRuns = lower.match(/[bcdfghjklmnpqrstvwxz]{5,}/g);
    if (consonantRuns) {
        for (const run of consonantRuns) {
            if (!/(ths|tch|ght|phr|sch|str|chr)/.test(run) || countRareBigrams(run) >= 1) {
                return true;
            }
        }
    }
    // 4b. 不合法的字首／字尾雙子音（英文與日文羅馬拼音不會以 db-、dj-、-sd、-jd 等開頭或結尾）
    if (/^[bcdfghjklmnpqrstvwxz]{2}/.test(lower) && !VALID_ONSETS.has(lower.substring(0, 2))) {
        return true;
    }
    if (/[bcdfghjklmnpqrstvwxz]{2}$/.test(lower) && !VALID_CODAS.has(lower.substring(lower.length - 2))) {
        return true;
    }
    // 5. 雙字母自然度檢查：英文與日文羅馬拼音幾乎不會同時出現多個極罕見雙字母（例如 djhwruinvljd）
    const rareCount = countRareBigrams(lower);
    const bigramTotal = lower.length - 1;
    if (lower.length >= 6 && rareCount >= 2 && rareCount / bigramTotal >= 0.2) {
        return true;
    }
    if (lower.length >= 5 && rareCount >= 3) {
        return true;
    }
    // 6. 長字串（≥ 7 字母）母音過少（< 20%）且帶有異常雙字母，或帶有非英文常見群的 4 連子音
    const vowelCount = (lower.match(/[aeiouy]/g) || []).length;
    if (lower.length >= 7 && vowelCount / lower.length < 0.2) {
        if (rareCount >= 1) {
            return true;
        }
        const fourConsonants = lower.match(/[bcdfghjklmnpqrstvwxz]{4,}/g);
        if (fourConsonants && fourConsonants.some(run => !/(ths|tch|ght|phr|sch|str|chr|fth)/.test(run))) {
            return true;
        }
    }
    // 7. 7 個字母以上，而且 90% 以上都集中在鍵盤的中排或下排（例如全部在中排 asdfghjkl）
    // 上排不納入，因為 property、typewriter 這類正常英文字的字母剛好都在上排
    if (lower.length >= 7) {
        for (const row of KEYBOARD_ROWS.slice(1)) {
            const inRow = Array.from(lower).filter(ch => row.includes(ch)).length;
            if (inRow / lower.length >= 0.9) {
                return true;
            }
        }
        // 同一個 3 個字母的片段出現 3 次以上（例如 asdasdasd）
        const counts = {};
        for (let i = 0; i + 3 <= lower.length; i++) {
            const piece = lower.substring(i, i + 3);
            counts[piece] = (counts[piece] || 0) + 1;
            if (counts[piece] >= 3) {
                return true;
            }
        }
    }
    return false;
}

function looksLikeKeyboardMash(token) {
    const lower = token.toLowerCase();
    if (/^[a-z]+$/.test(lower)) {
        return looksLikeAlphaMash(lower);
    }
    // 英數混雜亂打（例如 asdf1234、dber9wevsd88、djh29fjk、a1b2c8e9）；正常詞如 tokyo2026 會放行
    if (/^[a-z0-9]+$/.test(lower) && /[a-z]/.test(lower) && /[0-9]/.test(lower)) {
        // 用連續段落數判斷英數交錯（避免單一數字被正則吃掉漏算，例如 dber9wevsd88 → 4 段）
        const chunks = lower.match(/[a-z]+|[0-9]+/g) || [];
        if (lower.length >= 6 && chunks.length >= 4) {
            return true;
        }
        // 把數字抽掉後的字母串，或任一獨立字母段本身像亂打，也判為亂打（tokyo2026 → tokyo 會安全放行）
        const lettersOnly = lower.replace(/[0-9]+/g, "");
        if (looksLikeAlphaMash(lettersOnly)) {
            return true;
        }
        if (chunks.some(chunk => /^[a-z]{4,}$/.test(chunk) && looksLikeAlphaMash(chunk))) {
            return true;
        }
    }
    return false;
}


/**
 * 檢查輸入。沒問題回傳 null，有疑慮回傳：
 * { type, message, detail?, suggestion? }
 */
function detectInputProblem(rawText) {
    const text = rawText.trim();
    if (text === "") {
        return null;
    }
    const compact = text.replace(/\s+/g, "");

    // 1. 編碼錯誤產生的亂碼
    if (text.includes("\uFFFD") || /[ÃÂ][\u0080-\u00BF]|ä¸|æ–|ã€|ï¼/.test(text)) {
        return {
            type: "garbled",
            message: "輸入內容看起來是亂碼（可能是編碼錯誤）。",
            detail: "請確認是否從別處複製貼上，或直接重新輸入。"
        };
    }

    // 2. 含有注音符號
    const zhuyinCount = Array.from(compact).filter(ch => ZHUYIN_CHAR.test(ch)).length;
    if (zhuyinCount > 0) {
        if (zhuyinCount / Array.from(compact).length >= 0.7) {
            // 幾乎全是注音：多半是想打英文，但輸入法還在注音模式
            const english = zhuyinToKeys(text);
            return {
                type: "zhuyin-mode",
                message: "你輸入的是注音符號，輸入法可能還停在中文（注音）模式。",
                detail: "如果你想搜尋英文，是不是要搜尋：「" + english + "」？",
                suggestion: english
            };
        }
        return {
            type: "zhuyin-leftover",
            message: "輸入中混有未完成的注音符號。",
            detail: "可能是輸入法選字沒有完成，請確認每個字都已經選好。"
        };
    }

    // 3. 完全沒有文字（只有符號或數字）
    if (!/\p{L}/u.test(text)) {
        return {
            type: "no-letters",
            message: "輸入內容沒有任何文字，只有符號或數字。",
            detail: "請輸入地區或景點名稱，例如「北海道」「富士山」。"
        };
    }

    // 4. 英文模式下打了注音（例如 su3cl3 = ㄋㄧˇㄏㄠˇ = 你好）
    // 排除連續 3 位以上數字（如 asdf1234）與重複聲調數字（如 route66）
    const tokens = text.toLowerCase().split(/\s+/);
    for (const token of tokens) {
        if (token.length < 3 || !/^[a-z0-9,.;\/\-]+$/.test(token) || !/[a-z]/.test(token)) {
            continue;
        }
        if (/\d{4,}/.test(token) || /([3467])\1/.test(token)) {
            continue;
        }
        const toneCount = Array.from(token).filter(ch => TONE_DIGITS.includes(ch)).length;
        const hasPunctuationKey = /[,.;\/\-]/.test(token);
        if (toneCount >= 2 || (toneCount >= 1 && hasPunctuationKey)) {
            return {
                type: "english-mode",
                message: "你可能在英文輸入法下打了注音。",
                detail: "「" + token + "」對應的注音是「" + keysToZhuyin(token) + "」。請切換成中文輸入法後重新輸入。"
            };
        }
    }

    // 5. 亂打（重複同一個字、沿著鍵盤連按、沒有母音的長字串）
    if (/(.)\1{4,}/u.test(compact) || tokens.some(looksLikeKeyboardMash)) {
        return {
            type: "mash",
            message: "輸入內容看起來像是亂打的。",
            detail: "請確認有沒有按錯鍵，或輸入法是否切換正確。"
        };
    }

    return null;
}


// ===== 畫面：警告框 =====
(function setup() {
    if (typeof document === "undefined") {
        return;
    }
    const form = document.getElementById("searchForm");
    const input = document.getElementById("searchInput");
    const status = document.getElementById("status");
    if (!form || !input || !status) {
        return;
    }

    const box = document.createElement("div");
    box.id = "inputWarning";
    box.className = "input-warning";
    box.setAttribute("role", "alert");
    box.hidden = true;
    status.parentNode.insertBefore(box, status);

    let bypass = false;   // 使用者按了「仍然搜尋」

    function addButton(parent, label, onClick, primary) {
        const btn = document.createElement("button");
        btn.type = "button";
        btn.textContent = label;
        if (primary) {
            btn.className = "iw-primary";
        }
        btn.addEventListener("click", onClick);
        parent.appendChild(btn);
    }

    function hideWarning() {
        box.hidden = true;
        box.replaceChildren();
    }

    function searchAgain(value) {
        input.value = value;
        bypass = true;
        form.requestSubmit();
    }

    function showWarning(problem) {
        box.replaceChildren();

        const title = document.createElement("p");
        title.className = "iw-title";
        title.textContent = "⚠ " + problem.message;
        box.appendChild(title);

        if (problem.detail) {
            const detail = document.createElement("p");
            detail.className = "iw-detail";
            detail.textContent = problem.detail;
            box.appendChild(detail);
        }

        const actions = document.createElement("div");
        actions.className = "iw-actions";
        if (problem.suggestion) {
            addButton(actions, "改搜「" + problem.suggestion + "」", () => searchAgain(problem.suggestion), true);
        }
        addButton(actions, "我再改一下", () => {
            hideWarning();
            input.focus();
            input.select();
        }, !problem.suggestion);
        addButton(actions, "仍然搜尋", () => searchAgain(input.value), false);
        box.appendChild(actions);

        box.hidden = false;
    }

    // 必須在 script.js 之前載入，這樣才能先攔截送出事件
    form.addEventListener("submit", function (event) {
        if (bypass) {
            bypass = false;
            hideWarning();
            return;
        }
        const problem = detectInputProblem(input.value);
        if (problem === null) {
            hideWarning();
            return;
        }
        event.preventDefault();
        event.stopImmediatePropagation();
        showWarning(problem);
    });

    // 開始重新輸入時，收起警告
    input.addEventListener("input", hideWarning);
})();

if (typeof module !== "undefined") {
    module.exports = { detectInputProblem, keysToZhuyin, zhuyinToKeys };
}