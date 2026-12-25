/**
 * 攒机页交互（B01 选件 + B02 实时总价与校验 + B06 一键改配）。
 *
 * 职责：维护九槽位选中状态、驱动选件弹层（复用 /api/hardware 查询）、
 * 槽位变更后调用 /api/build/check 展示服务端实时总价（含来源）与 block/warn 红黄提示，
 * 通过 /api/build/swap-options 预览同档位替代件，并把选件结果接入 B03 的保存接口。
 *
 * 计价与兼容一律以服务端 check 结果为准，前端不自行算价、不自行判兼容。
 */
(function () {
    'use strict';

    var PAGE_SIZE = 12;
    var CHECK_DEBOUNCE_MS = 250;

    var notice = document.getElementById('buildNotice');
    var grandTotal = document.getElementById('grandTotal');
    var totalSource = document.getElementById('totalSource');
    var selectedCount = document.getElementById('selectedCount');
    var saveBtn = document.getElementById('saveBtn');
    var saveTitle = document.getElementById('saveTitle');
    var saveStatus = document.getElementById('saveStatus');
    var savePriceWarning = document.getElementById('savePriceWarning');
    var compatPanel = document.getElementById('compatPanel');
    var compatBlock = document.getElementById('compatBlock');
    var compatWarn = document.getElementById('compatWarn');

    var pickModalEl = document.getElementById('pickModal');
    var pickModalHint = document.getElementById('pickModalHint');
    var pickKeyword = document.getElementById('pickKeyword');
    var pickSort = document.getElementById('pickSort');
    var pickReset = document.getElementById('pickReset');
    var pickResults = document.getElementById('pickResults');
    var pickPager = document.getElementById('pickPager');
    var pickPrev = document.getElementById('pickPrev');
    var pickNext = document.getElementById('pickNext');
    var pickPageInfo = document.getElementById('pickPageInfo');

    var swapModalEl = document.getElementById('swapModal');
    var swapModalHint = document.getElementById('swapModalHint');
    var swapBase = document.getElementById('swapBase');
    var swapResults = document.getElementById('swapResults');

    /** 槽位代码 -> 中文名，从卡片读取，供提示文案使用。 */
    var slotLabels = {};
    /** 槽位代码 -> 选中项 {id, brand, model, price, platform, priceStatus, note, category}。 */
    var selections = {};
    /** 槽位代码 -> 数量（1~9）。 */
    var quantities = {};
    /** 槽位代码 -> checkbox 元素（仅显示器等 optional 槽位）。 */
    var notNeededBoxes = {};

    /** 当前弹层正在为哪个槽位选件。 */
    var activeSlot = null;
    var pickPage = 1;
    var pickTotalPages = 0;

    var pickModal = null;
    var swapModal = null;
    var swapSlot = null;

    /** 实时试算：防抖计时器与请求序号（只采纳最后一次响应，防竞态）。 */
    var checkTimer = null;
    var checkSeq = 0;
    /** 最近一次试算是否存在阻断 / 缺价件，供保存前拦截与提示。 */
    var lastHasBlock = false;
    var lastUnavailableCount = 0;

    // ---------- 工具 ----------

    function showNotice(message, kind) {
        if (!message) {
            notice.classList.add('d-none');
            return;
        }
        notice.textContent = message;
        notice.className = 'alert mt-3 alert-' + (kind || 'info');
    }

    /** 价格文案：有效最低价 + 来源平台 + 状态提示；无价显示「暂无报价」。 */
    function priceText(item) {
        if (item == null) {
            return '';
        }
        if (item.price == null) {
            return '暂无报价';
        }
        var text = '¥' + Number(item.price).toFixed(2);
        if (item.platform) {
            text += ' · ' + platformName(item.platform);
        }
        return text;
    }

    function platformName(code) {
        var names = { JD: '京东', TAOBAO: '淘宝', PDD: '拼多多' };
        return names[code] || code;
    }

    function nodeFor(attr, code) {
        return document.querySelector('[' + attr + '="' + code + '"]');
    }

    function readSlots() {
        var cards = document.querySelectorAll('.slot-card');
        cards.forEach(function (card) {
            var code = card.getAttribute('data-slot');
            var labelEl = card.querySelector('.card-header span');
            slotLabels[code] = labelEl ? labelEl.textContent.trim() : code;

            var qtyInput = nodeFor('data-qty-for', code);
            quantities[code] = 1;
            if (qtyInput) {
                qtyInput.addEventListener('input', function () {
                    var v = parseInt(qtyInput.value, 10);
                    if (isNaN(v) || v < 1) {
                        v = 1;
                    }
                    if (v > 9) {
                        v = 9;
                        qtyInput.value = '9';
                    }
                    quantities[code] = v;
                    renderSummary();
                    scheduleCheck();
                });
            }

            var notNeeded = nodeFor('data-notneeded-for', code);
            if (notNeeded) {
                notNeededBoxes[code] = notNeeded;
                notNeeded.addEventListener('change', function () {
                    if (notNeeded.checked) {
                        selections[code] = null;
                        renderSlot(code);
                    }
                    renderSummary();
                    scheduleCheck();
                });
            }

            var pickBtn = nodeFor('data-pick-for', code);
            if (pickBtn) {
                pickBtn.addEventListener('click', function () { openPicker(code); });
            }

            var swapBtn = nodeFor('data-swap-for', code);
            if (swapBtn) {
                swapBtn.addEventListener('click', function () { openSwap(code); });
            }

            var clearBtn = nodeFor('data-clear-for', code);
            if (clearBtn) {
                clearBtn.addEventListener('click', function () {
                    selections[code] = null;
                    if (notNeededBoxes[code]) {
                        notNeededBoxes[code].checked = false;
                    }
                    renderSlot(code);
                    renderSummary();
                    scheduleCheck();
                });
            }
        });
    }

    // ---------- 槽位渲染 ----------

    function renderSlot(code) {
        var item = selections[code];
        var skipped = notNeededBoxes[code] && notNeededBoxes[code].checked;
        var emptyEl = nodeFor('data-empty-for', code);
        var selectedEl = nodeFor('data-selected-for', code);
        var modelEl = nodeFor('data-model-for', code);
        var priceEl = nodeFor('data-price-for', code);
        var noteEl = nodeFor('data-note-for', code);
        var swapBtn = nodeFor('data-swap-for', code);
        if (swapBtn) {
            swapBtn.disabled = !(item && !skipped);
        }

        if (item && !skipped) {
            emptyEl.classList.add('d-none');
            selectedEl.classList.remove('d-none');
            modelEl.textContent = (item.brand ? item.brand + ' ' : '') + item.model;
            priceEl.textContent = priceText(item);
            noteEl.textContent = item.note ? '（' + item.note + '）' : '';
        } else {
            selectedEl.classList.add('d-none');
            emptyEl.classList.remove('d-none');
            emptyEl.textContent = skipped ? '已标记不需要' : '尚未选件';
        }
    }

    function selectedItemCount() {
        var count = 0;
        Object.keys(selections).forEach(function (code) {
            if (notNeededBoxes[code] && notNeededBoxes[code].checked) {
                return;
            }
            if (selections[code]) {
                count++;
            }
        });
        return count;
    }

    /** 即时反馈件数；总价与兼容结论由服务端 check 覆盖，前端不自行算价。 */
    function renderSummary() {
        selectedCount.textContent = '已选 ' + selectedItemCount() + ' 件';
    }

    // ---------- 实时试算（B02）----------

    /** 组装与 B03 一致的槽位明细。 */
    function collectItems() {
        var items = [];
        Object.keys(selections).forEach(function (code) {
            if (notNeededBoxes[code] && notNeededBoxes[code].checked) {
                return;
            }
            var item = selections[code];
            if (!item) {
                return;
            }
            items.push({
                hardwareId: item.id,
                category: code,
                qty: quantities[code] || 1
            });
        });
        return items;
    }

    function scheduleCheck() {
        clearTimeout(checkTimer);
        checkTimer = setTimeout(runCheck, CHECK_DEBOUNCE_MS);
    }

    function runCheck() {
        var items = collectItems();
        var seq = ++checkSeq;
        if (!items.length) {
            lastHasBlock = false;
            lastUnavailableCount = 0;
            renderSavePriceWarning();
            grandTotal.textContent = '¥0.00';
            totalSource.textContent = '选取件后自动计算';
            renderCompat({ hasBlock: false, warnCount: 0, compatResults: [] });
            return;
        }
        grandTotal.textContent = '计算中…';
        fetch('/api/build/check', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json', 'Accept': 'application/json' },
            body: JSON.stringify({ items: items })
        })
            .then(function (resp) { return resp.json(); })
            .then(function (body) {
                if (seq !== checkSeq) {
                    return;
                }
                if (body.code !== 0 || !body.data) {
                    grandTotal.textContent = '—';
                    totalSource.textContent = '试算失败，请稍后重试';
                    return;
                }
                renderCheckResult(body.data);
            })
            .catch(function () {
                if (seq !== checkSeq) {
                    return;
                }
                grandTotal.textContent = '—';
                totalSource.textContent = '试算失败，请稍后重试';
            });
    }

    function renderCheckResult(data) {
        lastHasBlock = !!data.hasBlock;
        lastUnavailableCount = !data.complete && data.unavailableCount > 0 ? data.unavailableCount : 0;
        renderSavePriceWarning();
        grandTotal.textContent = '¥' + Number(data.totalPrice).toFixed(2);
        if (lastUnavailableCount > 0) {
            totalSource.textContent = lastUnavailableCount + ' 件暂无报价，未计入总价';
        } else if (data.referencePriceCount > 0) {
            totalSource.textContent = '含 ' + data.referencePriceCount + ' 件参考价，来源见各槽位';
        } else {
            totalSource.textContent = '含来源平台 · 与硬件库同源';
        }
        renderCompat(data);
    }

    function renderSavePriceWarning() {
        if (!savePriceWarning) {
            return;
        }
        if (lastUnavailableCount > 0) {
            savePriceWarning.textContent = '当前配置含 ' + lastUnavailableCount
                + ' 件缺价硬件，未计入总价，不能保存。请替换为有报价的型号（参考价可使用）后重试。';
            savePriceWarning.classList.remove('d-none');
        } else {
            savePriceWarning.classList.add('d-none');
        }
    }

    function renderCompat(data) {
        var results = data.compatResults || [];
        var blocks = results.filter(function (r) { return r.level === 'BLOCK'; });
        var warns = results.filter(function (r) { return r.level === 'WARN'; });

        if (blocks.length) {
            compatBlock.innerHTML = '<strong>存在不兼容配置：</strong><ul class="mb-0">'
                + blocks.map(function (r) { return '<li>' + escapeHtml(r.message) + '</li>'; }).join('')
                + '</ul>';
            compatBlock.classList.remove('d-none');
        } else {
            compatBlock.classList.add('d-none');
        }

        if (warns.length) {
            compatWarn.innerHTML = '<strong>提醒（' + warns.length + '）：</strong><ul class="mb-0">'
                + warns.map(function (r) { return '<li>' + escapeHtml(r.message) + '</li>'; }).join('')
                + '</ul>';
            compatWarn.classList.remove('d-none');
        } else {
            compatWarn.classList.add('d-none');
        }

        if (blocks.length || warns.length) {
            compatPanel.classList.remove('d-none');
        } else {
            compatPanel.classList.add('d-none');
        }
    }

    // ---------- 选件弹层 ----------

    function openPicker(code) {
        activeSlot = code;
        pickPage = 1;
        pickKeyword.value = '';
        pickSort.value = '';
        pickModalHint.textContent = '为「' + (slotLabels[code] || code) + '」选择硬件';
        if (pickModal && window.bootstrap) {
            pickModal.show();
        }
        loadPickResults();
    }

    function loadPickResults() {
        if (!activeSlot) {
            return;
        }
        var params = new URLSearchParams();
        params.set('category', activeSlot);
        params.set('page', String(pickPage));
        params.set('size', String(PAGE_SIZE));
        var keyword = pickKeyword.value.trim();
        if (keyword) {
            params.set('keyword', keyword);
        }
        var sort = pickSort.value;
        if (sort) {
            params.set('sort', sort);
        }

        pickResults.innerHTML = '<div class="text-muted small">加载中…</div>';
        fetch('/api/hardware?' + params.toString(), { headers: { 'Accept': 'application/json' } })
            .then(function (resp) { return resp.json(); })
            .then(function (body) {
                if (body.code !== 0 || !body.data) {
                    pickResults.innerHTML = '<div class="alert alert-danger small">查询失败：'
                        + escapeHtml(body.message || '未知错误') + '</div>';
                    return;
                }
                renderPickResults(body.data);
            })
            .catch(function () {
                pickResults.innerHTML = '<div class="alert alert-danger small">查询失败，请稍后重试。</div>';
            });
    }

    function renderPickResults(data) {
        var items = data.items || [];
        if (!items.length) {
            pickResults.innerHTML = '<div class="text-muted small">没有符合条件的硬件，试试更换关键字或排序。</div>';
            pickTotalPages = 0;
            pickPager.classList.add('d-none');
            return;
        }

        var html = '<div class="list-group">';
        items.forEach(function (item) {
            var price = priceText(item);
            var note = item.note ? ' <span class="text-muted small">（' + escapeHtml(item.note) + '）</span>' : '';
            var perf = item.perfScore != null ? ' · 性能分 ' + item.perfScore : '';
            var selected = selections[activeSlot] && selections[activeSlot].id === item.id;
            html += '<div class="list-group-item d-flex align-items-center justify-content-between gap-3">'
                + '<div class="flex-grow-1">'
                + '<div class="fw-semibold">' + escapeHtml((item.brand || '') + ' ' + item.model) + '</div>'
                + '<div class="small text-muted">' + escapeHtml(price) + note + perf + '</div>'
                + '</div>'
                + '<button type="button" class="btn btn-sm '
                + (selected ? 'btn-secondary' : 'btn-outline-primary')
                + ' pick-choose" data-hardware-id="' + item.id + '">'
                + (selected ? '已选' : '选择') + '</button>'
                + '</div>';
        });
        html += '</div>';
        pickResults.innerHTML = html;

        pickResults.querySelectorAll('.pick-choose').forEach(function (btn) {
            btn.addEventListener('click', function () {
                var id = Number(btn.getAttribute('data-hardware-id'));
                chooseHardware(items, id);
            });
        });

        pickTotalPages = data.totalPages || 0;
        pickPage = data.page || 1;
        if (pickTotalPages > 1) {
            pickPager.classList.remove('d-none');
            pickPageInfo.textContent = '第 ' + pickPage + ' / ' + pickTotalPages + ' 页';
            pickPrev.disabled = pickPage <= 1;
            pickNext.disabled = pickPage >= pickTotalPages;
        } else {
            pickPager.classList.add('d-none');
        }
    }

    function chooseHardware(items, id) {
        var found = items.find(function (x) { return x.id === id; });
        if (!found) {
            return;
        }
        selections[activeSlot] = {
            id: found.id,
            category: found.category,
            brand: found.brand,
            model: found.model,
            price: found.price,
            platform: found.platform,
            priceStatus: found.priceStatus,
            note: found.note
        };
        if (notNeededBoxes[activeSlot]) {
            notNeededBoxes[activeSlot].checked = false;
        }
        renderSlot(activeSlot);
        renderSummary();
        scheduleCheck();
        if (pickModal && window.bootstrap) {
            pickModal.hide();
        }
    }

    // ---------- 一键改配（B06）----------

    function openSwap(code) {
        var current = selections[code];
        if (!current) {
            return;
        }
        swapSlot = code;
        swapModalHint.textContent = '为「' + (slotLabels[code] || code) + '」寻找同档位替代件';
        swapBase.textContent = '当前：' + (current.brand ? current.brand + ' ' : '') + current.model
            + ' · ' + priceText(current);
        swapResults.innerHTML = '<div class="text-muted small">加载中…</div>';
        if (swapModal && window.bootstrap) {
            swapModal.show();
        }
        loadSwapOptions();
    }

    function loadSwapOptions() {
        if (!swapSlot) {
            return;
        }
        fetch('/api/build/swap-options', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json', 'Accept': 'application/json' },
            body: JSON.stringify({ items: collectItems(), targetSlot: swapSlot })
        })
            .then(function (resp) { return resp.json(); })
            .then(function (body) {
                if (body.code !== 0 || !body.data) {
                    swapResults.innerHTML = '<div class="alert alert-danger small">查询失败：'
                        + escapeHtml(body.message || '未知错误') + '</div>';
                    return;
                }
                renderSwapOptions(body.data);
            })
            .catch(function () {
                swapResults.innerHTML = '<div class="alert alert-danger small">查询失败，请稍后重试。</div>';
            });
    }

    function renderSwapOptions(data) {
        var options = data.options || [];
        if (!options.length) {
            swapResults.innerHTML = '<div class="text-muted small">没有找到同档位替代件。</div>';
            return;
        }

        var html = '<div class="list-group">';
        options.forEach(function (option) {
            var name = escapeHtml((option.brand ? option.brand + ' ' : '') + option.model);
            var status = option.priceStatus === 'REFERENCE_PRICE' ? ' · 参考价' : '';
            var total = option.totalPrice == null ? '—' : '¥' + Number(option.totalPrice).toFixed(2);
            var incomplete = option.complete ? '' : ' · 含缺价件';
            var compat = option.hasBlock
                ? '<span class="text-danger">替换后不兼容</span>'
                : '<span class="text-success">替换后兼容</span>';
            html += '<div class="list-group-item">'
                + '<div class="fw-semibold">' + name + '</div>'
                + '<div class="small text-muted">'
                + escapeHtml(priceText(option)) + status
                + ' · 价差 ' + escapeHtml(option.priceDeltaText)
                + ' · 性能差 ' + escapeHtml(option.perfDeltaText)
                + ' · 替换后总价 ' + total + incomplete
                + '</div>'
                + '<div class="small mt-1">' + compat + '</div>'
                + '<button type="button" class="btn btn-sm btn-outline-primary swap-apply mt-2"'
                + ' data-hardware-id="' + option.hardwareId + '"'
                + (option.hasBlock ? ' disabled' : '') + '>'
                + (option.hasBlock ? '不兼容' : '应用改配') + '</button>'
                + '</div>';
        });
        html += '</div>';
        swapResults.innerHTML = html;

        swapResults.querySelectorAll('.swap-apply').forEach(function (btn) {
            btn.addEventListener('click', function () {
                var id = Number(btn.getAttribute('data-hardware-id'));
                var option = options.find(function (x) { return x.hardwareId === id; });
                if (option) {
                    applySwap(option);
                }
            });
        });
    }

    function applySwap(option) {
        if (!swapSlot || option.hasBlock) {
            return;
        }
        selections[swapSlot] = {
            id: option.hardwareId,
            category: option.category,
            brand: option.brand,
            model: option.model,
            price: option.price,
            platform: option.platform,
            priceStatus: option.priceStatus,
            note: option.priceDeltaText + ' / ' + option.perfDeltaText
        };
        if (notNeededBoxes[swapSlot]) {
            notNeededBoxes[swapSlot].checked = false;
        }
        renderSlot(swapSlot);
        renderSummary();
        scheduleCheck();
        if (swapModal && window.bootstrap) {
            swapModal.hide();
        }
        showNotice('已替换为 ' + (option.brand ? option.brand + ' ' : '') + option.model
            + '，已重新计价与校验。', 'success');
    }

    // ---------- 保存接入 ----------

    function buildSaveCommand() {
        var title = saveTitle && saveTitle.value ? saveTitle.value.trim() : '我的攒机方案';
        var status = saveStatus ? parseInt(saveStatus.value, 10) : 0;
        return {
            title: title || '我的攒机方案',
            source: 'MANUAL',
            status: status === 1 ? 1 : 0,
            items: collectItems()
        };
    }

    function saveBuild() {
        var command = buildSaveCommand();
        if (!command.items.length) {
            showNotice('请先至少选择一个槽位的硬件再保存。', 'warning');
            return;
        }
        if (lastHasBlock) {
            showNotice('存在不兼容配置，请调整后再保存。', 'danger');
            return;
        }
        if (lastUnavailableCount > 0) {
            showNotice('当前配置含 ' + lastUnavailableCount
                + ' 件缺价硬件，未计入总价，不能保存；请替换为有报价的型号。', 'warning');
            return;
        }
        saveBtn.disabled = true;
        fetch('/api/build', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json', 'Accept': 'application/json' },
            body: JSON.stringify(command)
        })
            .then(function (resp) {
                if (resp.status === 401) {
                    return { code: 401, message: '请先登录再保存方案' };
                }
                return resp.json();
            })
            .then(function (body) {
                if (body.code === 0) {
                    var data = body.data || {};
                    var msg = command.status === 1
                        ? '方案已公开保存，可在方案广场查看。'
                        : '方案已保存为草稿。';
                    if (data.shareCode) {
                        msg += ' 分享链接：/share/' + data.shareCode;
                    }
                    showNotice(msg, 'success');
                } else {
                    showNotice(body.message || '保存失败，请稍后重试。', 'danger');
                }
            })
            .catch(function () {
                showNotice('保存失败，请稍后重试。', 'danger');
            })
            .finally(function () {
                saveBtn.disabled = false;
            });
    }

    function escapeHtml(value) {
        if (value == null) {
            return '';
        }
        return String(value)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#39;');
    }

    // ---------- 初始化 ----------

    function init() {
        if (!notice || !grandTotal || !totalSource || !saveBtn) {
            return;
        }
        readSlots();
        Object.keys(selections).forEach(renderSlot);
        renderSummary();

        if (window.bootstrap && pickModalEl) {
            pickModal = new bootstrap.Modal(pickModalEl);
        }
        if (window.bootstrap && swapModalEl) {
            swapModal = new bootstrap.Modal(swapModalEl);
        }

        var searchTimer = null;
        pickKeyword.addEventListener('input', function () {
            clearTimeout(searchTimer);
            searchTimer = setTimeout(function () {
                pickPage = 1;
                loadPickResults();
            }, 250);
        });
        pickSort.addEventListener('change', function () {
            pickPage = 1;
            loadPickResults();
        });
        pickReset.addEventListener('click', function () {
            pickKeyword.value = '';
            pickSort.value = '';
            pickPage = 1;
            loadPickResults();
        });
        pickPrev.addEventListener('click', function () {
            if (pickPage > 1) {
                pickPage--;
                loadPickResults();
            }
        });
        pickNext.addEventListener('click', function () {
            if (pickPage < pickTotalPages) {
                pickPage++;
                loadPickResults();
            }
        });
        saveBtn.addEventListener('click', saveBuild);
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', init);
    } else {
        init();
    }
})();
