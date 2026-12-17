/**
 * AI 导购页面交互。
 *
 * 流程：输入 → 解析 → 回显确认 → 生成
 * 与后端契约见 AiRecommendRequest / AiRecommendResponse。
 */
(function () {
    'use strict';

    var MAX_LEN = 500;

    var inputSection = document.getElementById('inputSection');
    var confirmSection = document.getElementById('confirmSection');
    var resultSection = document.getElementById('resultSection');

    var demandText = document.getElementById('demandText');
    var charCount = document.getElementById('charCount');
    var textError = document.getElementById('textError');
    var submitBtn = document.getElementById('submitBtn');

    var budgetInput = document.getElementById('budget');
    var purposeSelect = document.getElementById('purpose');
    var resolutionSelect = document.getElementById('resolution');
    var withMonitorInput = document.getElementById('withMonitor');
    var monitorLabel = document.getElementById('monitorLabel');
    var extraNote = document.getElementById('extraNote');
    var confirmBtn = document.getElementById('confirmBtn');

    var noticeBanner = document.getElementById('noticeBanner');
    var fallbackBanner = document.getElementById('fallbackBanner');
    var missingAlert = document.getElementById('missingAlert');
    var missingText = document.getElementById('missingText');
    var buildList = document.getElementById('buildList');

    /** 当前是否已有请求在飞，防重复提交。 */
    var inFlight = false;

    /** 本次流程是否已进入降级（规则解析），供确认阶段继续展示横幅。 */
    var fallbackActive = false;

    // ---------- 工具 ----------

    /** 按码点计数，中文与 emoji 都算 1 个。 */
    function countChars(str) {
        return Array.from(str).length;
    }

    function showNotice(message) {
        if (!message) {
            noticeBanner.classList.add('d-none');
            return;
        }
        noticeBanner.textContent = message;
        noticeBanner.classList.remove('d-none');
    }

    function clearNotice() {
        showNotice('');
        fallbackBanner.classList.add('d-none');
    }

    /** 统一处理按钮的加载态。 */
    function setLoading(button, loading, loadingText, normalText) {
        button.disabled = loading;
        button.textContent = loading ? loadingText : normalText;
    }

    function switchSection(target) {
        [inputSection, confirmSection, resultSection].forEach(function (s) {
            s.classList.add('d-none');
        });
        target.classList.remove('d-none');
        window.scrollTo({ top: 0, behavior: 'smooth' });
    }

    // ---------- 字数统计 ----------

    demandText.addEventListener('input', function () {
        var len = countChars(demandText.value);
        charCount.textContent = len + ' / ' + MAX_LEN;
        charCount.className = len > MAX_LEN ? 'form-text text-danger'
            : len > MAX_LEN * 0.9 ? 'form-text text-warning' : 'form-text';
        submitBtn.disabled = len > MAX_LEN || inFlight;
        textError.textContent = len > MAX_LEN ? '超出 ' + (len - MAX_LEN) + ' 字' : '';
    });

    // ---------- 示例填入 ----------

    Array.prototype.forEach.call(document.querySelectorAll('.example-btn'), function (btn) {
        btn.addEventListener('click', function () {
            demandText.value = btn.textContent.trim();
            demandText.dispatchEvent(new Event('input'));
            demandText.focus();
        });
    });

    // ---------- 请求封装 ----------

    function postRecommend(payload) {
        return fetch('/api/ai/recommend', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            credentials: 'same-origin',
            body: JSON.stringify(payload)
        }).then(function (resp) {
            if (resp.status === 401) {
                var err = new Error('UNAUTHORIZED');
                err.code = 401;
                throw err;
            }
            if (!resp.ok) {
                var e2 = new Error('HTTP_' + resp.status);
                e2.code = resp.status;
                throw e2;
            }
            return resp.json();
        });
    }

    function handleError(err) {
        if (err && err.code === 401) {
            showNotice('登录已过期，正在跳转到登录页…');
            setTimeout(function () {
                window.location.href = '/login?returnUrl=' + encodeURIComponent(window.location.pathname);
            }, 1200);
            return;
        }
        if (err && err.code >= 400 && err.code < 500) {
            showNotice('请求有误：' + (err.message || '请检查输入内容'));
            return;
        }
        if (err && err.code >= 500) {
            showNotice('服务暂时不可用，请稍后重试');
            return;
        }
        showNotice('网络连接失败，请检查网络后重试');
    }

    // ---------- 第一步：提交原始描述 ----------

    submitBtn.addEventListener('click', function () {
        if (inFlight) {
            return;
        }
        var text = demandText.value.trim();
        if (!text) {
            textError.textContent = '请输入需求描述';
            return;
        }
        if (countChars(text) > MAX_LEN) {
            textError.textContent = '需求描述最多 ' + MAX_LEN + ' 字';
            return;
        }
        textError.textContent = '';
        clearNotice();
        fallbackActive = false;

        inFlight = true;
        setLoading(submitBtn, true, '解析中…', '生成配置');

        postRecommend({ text: text })
            .then(function (body) {
                if (body.code !== 0) {
                    showNotice(body.message || '解析失败');
                    return;
                }
                renderResult(body.data, text);
            })
            .catch(handleError)
            .finally(function () {
                inFlight = false;
                setLoading(submitBtn, false, '解析中…', '生成配置');
            });
    });

    // ---------- 第二步：回显与确认 ----------

    function renderResult(data, originalText) {
        if (data.explanationFallback && data.explanationNotice) {
            showNotice(data.explanationNotice);
        }
        if (data.fallback) {
            fallbackActive = true;
            fallbackBanner.classList.remove('d-none');
        }
        if (data.notice) {
            showNotice(data.notice);
        } else if (data.explanationFallback && data.explanationNotice) {
            showNotice(data.explanationNotice);
        }

        var req = data.requirement || {};
        budgetInput.value = req.budget != null ? req.budget : '';
        purposeSelect.value = req.purpose || '';
        resolutionSelect.value = req.resolution || '';
        withMonitorInput.checked = req.withMonitor !== false;
        updateMonitorLabel();
        extraNote.value = req.extraNote || originalText || '';

        var missing = req.missingFields || [];
        highlightMissing(missing);

        if (data.stage === 'RECOMMENDED') {
            renderBuilds(data.builds || []);
            switchSection(resultSection);
            return;
        }
        switchSection(confirmSection);
    }

    function highlightMissing(missing) {
        var labels = { budget: '预算', purpose: '用途', description: '更具体的描述' };
        var text = missing.map(function (m) { return labels[m] || m; }).join('、');

        if (missing.length > 0) {
            missingText.textContent = text;
            missingAlert.classList.remove('d-none');
        } else {
            missingAlert.classList.add('d-none');
        }

        budgetInput.classList.toggle('is-invalid', missing.indexOf('budget') >= 0);
        purposeSelect.classList.toggle('is-invalid', missing.indexOf('purpose') >= 0);
    }

    function updateMonitorLabel() {
        monitorLabel.textContent = withMonitorInput.checked ? '需要显示器' : '不需要显示器';
    }

    withMonitorInput.addEventListener('change', updateMonitorLabel);

    document.getElementById('requirementForm').addEventListener('submit', function (e) {
        e.preventDefault();
        if (inFlight) {
            return;
        }
        clearNotice();

        var budget = budgetInput.value ? parseInt(budgetInput.value, 10) : null;
        var purpose = purposeSelect.value || null;

        inFlight = true;
        setLoading(confirmBtn, true, '生成中…', '确认并生成方案');

        postRecommend({
            requirement: {
                budget: budget,
                purpose: purpose,
                resolution: resolutionSelect.value || null,
                withMonitor: withMonitorInput.checked,
                extraNote: extraNote.value,
                confidence: 1.0
            }
        })
            .then(function (body) {
                if (body.code !== 0) {
                    showNotice(body.message || '生成失败');
                    return;
                }
                if (body.data.stage === 'NEED_MORE_INFO') {
                    showNotice(body.data.notice);
                    highlightMissing((body.data.requirement || {}).missingFields || []);
                    if (fallbackActive) {
                        fallbackBanner.classList.remove('d-none');
                    }
                    return;
                }
                if (fallbackActive) {
                    fallbackBanner.classList.remove('d-none');
                }
                renderBuilds(body.data.builds || []);
                switchSection(resultSection);
            })
            .catch(handleError)
            .finally(function () {
                inFlight = false;
                setLoading(confirmBtn, false, '生成中…', '确认并生成方案');
            });
    });

    document.getElementById('backBtn').addEventListener('click', function () {
        clearNotice();
        fallbackActive = false;
        switchSection(inputSection);
        demandText.focus();
    });

    // ---------- 第三步：结果 ----------

    var SLOT_LABELS = {
        CPU: 'CPU', MOTHERBOARD: '主板', RAM: '内存', GPU: '显卡', SSD: '硬盘',
        PSU: '电源', CASE: '机箱', COOLER: '散热器', MONITOR: '显示器'
    };

    function el(tag, className, text) {
        var node = document.createElement(tag);
        if (className) { node.className = className; }
        if (text != null) { node.textContent = String(text); }
        return node;
    }

    function renderBuilds(builds) {
        buildList.textContent = '';
        if (!builds || builds.length === 0) {
            var col = el('div', 'col-12');
            col.appendChild(el('div', 'alert alert-secondary mb-0',
                '当前预算与条件下没有可用方案，请调整预算或需求后重试。'));
            buildList.appendChild(col);
            return;
        }
        builds.forEach(function (b, index) {
            var col = el('div', 'col-12');
            var card = el('div', 'card');
            var head = el('div', 'card-header d-flex justify-content-between align-items-center');
            head.appendChild(el('span', null, '方案 ' + (index + 1) + ' · 综合分 ' + (b.score != null ? b.score : '-')));
            head.appendChild(el('span', 'text-muted small', '总价 ¥' + (b.totalPrice != null ? b.totalPrice : '-')));
            card.appendChild(head);
            var bodyEl = el('div', 'card-body');
            var table = el('table', 'table table-sm align-middle mb-0');
            var thead = el('thead');
            var htr = el('tr');
            ['槽位', '型号', '价格', '选型理由'].forEach(function (h) { htr.appendChild(el('th', 'text-muted small', h)); });
            thead.appendChild(htr);
            table.appendChild(thead);
            var tbody = el('tbody');
            var picks = b.picks || {};
            var explanations = b.explanations || {};
            var slotOrder = ['CPU','MOTHERBOARD','RAM','GPU','SSD','PSU','CASE','COOLER','MONITOR'];
            slotOrder.forEach(function (slot) {
                var pick = picks[slot];
                if (!pick) { return; }
                var tr = el('tr');
                tr.appendChild(el('td', null, SLOT_LABELS[slot] || slot));
                tr.appendChild(el('td', null, (pick.brand || '') + ' ' + (pick.model || '')));
                var priceText = pick.price != null ? ('¥' + pick.price) : '-';
                if (pick.priceStatus === 'REFERENCE_PRICE') { priceText += '（参考价）'; }
                tr.appendChild(el('td', null, priceText));
                tr.appendChild(el('td', 'small', explanations[slot] || ''));
                tbody.appendChild(tr);
            });
            table.appendChild(tbody);
            bodyEl.appendChild(table);
            card.appendChild(bodyEl);
            col.appendChild(card);
            buildList.appendChild(col);
        });
    }

    document.getElementById('restartBtn').addEventListener('click', function () {
        clearNotice();
        fallbackActive = false;
        switchSection(inputSection);
        demandText.focus();
    });

})();
