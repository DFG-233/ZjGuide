/**
 * 攒机页交互（B01）。
 *
 * 职责：维护九槽位选中状态、驱动选件弹层（复用 /api/hardware 查询）、
 * 展示有效最低价、累计预估合计，并把选件结果接入 B03 的保存接口。
 *
 * 不做：服务端实时计价与兼容提示（B02）；本文件的合计仅为选件即时反馈，
 * 保存时由 BuildService 按 P02 权威重算、按兼容引擎校验。
 */
(function () {
    'use strict';

    var PAGE_SIZE = 12;

    var notice = document.getElementById('buildNotice');
    var grandTotal = document.getElementById('grandTotal');
    var selectedCount = document.getElementById('selectedCount');
    var saveBtn = document.getElementById('saveBtn');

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
                });
            }

            var pickBtn = nodeFor('data-pick-for', code);
            if (pickBtn) {
                pickBtn.addEventListener('click', function () { openPicker(code); });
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

    function renderSummary() {
        var count = 0;
        var total = 0;
        var hasUnpriced = false;
        Object.keys(selections).forEach(function (code) {
            if (notNeededBoxes[code] && notNeededBoxes[code].checked) {
                return;
            }
            var item = selections[code];
            if (!item) {
                return;
            }
            count++;
            if (item.price == null) {
                hasUnpriced = true;
                return;
            }
            total += Number(item.price) * (quantities[code] || 1);
        });
        grandTotal.textContent = '¥' + total.toFixed(2);
        selectedCount.textContent = '已选 ' + count + ' 件';
        if (hasUnpriced) {
            showNotice('部分所选硬件暂无报价，未计入预估合计；保存时以服务端计价为准。', 'warning');
        } else if (!notice.classList.contains('d-none') && notice.classList.contains('alert-warning')) {
            showNotice('');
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
        if (pickModal && window.bootstrap) {
            pickModal.hide();
        }
    }

    // ---------- 保存接入 ----------

    function buildSaveCommand() {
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
        return {
            title: '我的攒机方案',
            source: 'MANUAL',
            status: 0,
            items: items
        };
    }

    function saveBuild() {
        var command = buildSaveCommand();
        if (!command.items.length) {
            showNotice('请先至少选择一个槽位的硬件再保存。', 'warning');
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
                    showNotice('方案已保存。', 'success');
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
        if (!notice || !grandTotal || !saveBtn) {
            return;
        }
        readSlots();
        Object.keys(selections).forEach(renderSlot);
        renderSummary();

        if (window.bootstrap && pickModalEl) {
            pickModal = new bootstrap.Modal(pickModalEl);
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
