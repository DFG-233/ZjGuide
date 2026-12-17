/**
 * 后台兼容规则管理页面交互（C04）。
 * 与后端契约见 CompatRuleApi / CompatRuleView / CompatPreviewRequest。
 */
(function () {
    'use strict';

    var rules = [];
    var parts = [];
    var currentCode = '';
    var editModal = null;

    var pageAlert = document.getElementById('pageAlert');
    var ruleTable = document.getElementById('ruleTable');
    var ruleBody = document.getElementById('ruleBody');
    var emptyState = document.getElementById('emptyState');
    var editModalEl = document.getElementById('editModal');
    var editForm = document.getElementById('editForm');
    var editCode = document.getElementById('editCode');
    var editCodeValue = document.getElementById('editCodeValue');
    var editLabel = document.getElementById('editLabel');
    var editValueLabel = document.getElementById('editValueLabel');
    var editField = document.getElementById('editField');
    var editValue = document.getElementById('editValue');
    var editHint = document.getElementById('editHint');
    var partForm = document.getElementById('partForm');
    var partSlot = document.getElementById('partSlot');
    var partCategory = document.getElementById('partCategory');
    var partQty = document.getElementById('partQty');
    var partPerf = document.getElementById('partPerf');
    var partTags = document.getElementById('partTags');
    var selectedWrap = document.getElementById('selectedWrap');
    var selectedBody = document.getElementById('selectedBody');
    var previewBtn = document.getElementById('previewBtn');
    var clearBtn = document.getElementById('clearBtn');
    var previewResult = document.getElementById('previewResult');
    var resultBody = document.getElementById('resultBody');

    function showAlert(message, type) {
        if (!message) {
            pageAlert.classList.add('d-none');
            return;
        }
        pageAlert.className = 'alert alert-' + (type || 'info');
        pageAlert.textContent = message;
        pageAlert.classList.remove('d-none');
    }

    function handleError(err) {
        if (err && err.code === 401) {
            window.location.href = '/login?returnUrl=' + encodeURIComponent(window.location.pathname);
            return;
        }
        if (err && err.code === 403) {
            showAlert('没有访问权限', 'danger');
            return;
        }
        if (err && err.code >= 400 && err.code < 500) {
            showAlert('请求有误：' + (err.message || '请检查输入'), 'danger');
            return;
        }
        if (err && err.code >= 500) {
            showAlert('服务暂时不可用，请稍后重试', 'danger');
            return;
        }
        showAlert('网络连接失败，请检查网络后重试', 'danger');
    }

    function request(url, options) {
        var opts = options || {};
        opts.credentials = 'same-origin';
        opts.headers = opts.headers || {};
        if (opts.body) {
            opts.headers['Content-Type'] = 'application/json';
        }
        return fetch(url, opts).then(function (resp) {
            return resp.json().catch(function () { return null; }).then(function (json) {
                if (resp.status === 401) { throw { code: 401 }; }
                if (resp.status === 403) {
                    throw { code: 403, message: (json && json.message) || '没有访问权限' };
                }
                if (!resp.ok) {
                    throw {
                        code: json && json.code ? json.code : resp.status,
                        message: (json && json.message) || ('HTTP ' + resp.status)
                    };
                }
                if (!json || json.code !== 0) {
                    throw { code: json ? json.code : 0, message: (json && json.message) || '操作失败' };
                }
                return json.data;
            });
        });
    }

    function cell(text) {
        var td = document.createElement('td');
        td.textContent = text == null ? '' : String(text);
        return td;
    }

    function codeCell(text) {
        var td = cell(text);
        td.className = 'font-monospace small text-break';
        return td;
    }

    function badge(text, type) {
        var span = document.createElement('span');
        span.className = 'badge text-bg-' + type;
        span.textContent = text;
        return span;
    }

    function actionButton(label, cls, handler) {
        var btn = document.createElement('button');
        btn.type = 'button';
        btn.className = 'btn btn-sm ' + cls;
        btn.textContent = label;
        btn.addEventListener('click', handler);
        return btn;
    }

    function loadRules() {
        request('/admin/api/compat-rules').then(function (data) {
            rules = data || [];
            renderRules();
        }).catch(handleError);
    }

    function renderRules() {
        ruleBody.textContent = '';
        if (!rules.length) {
            ruleTable.classList.add('d-none');
            emptyState.classList.remove('d-none');
            return;
        }
        emptyState.classList.add('d-none');
        ruleTable.classList.remove('d-none');

        rules.forEach(function (rule) {
            var tr = document.createElement('tr');
            tr.appendChild(cell(rule.code));

            var levelTd = document.createElement('td');
            levelTd.appendChild(badge(
                rule.level,
                rule.level === 'BLOCK' ? 'danger' : (rule.level === 'WARN' ? 'warning' : 'secondary')
            ));
            tr.appendChild(levelTd);

            tr.appendChild(codeCell(rule.cond));
            tr.appendChild(cell(rule.messageTemplate));

            var statusTd = document.createElement('td');
            statusTd.appendChild(badge(
                rule.enabled === 1 ? '启用' : '停用',
                rule.enabled === 1 ? 'success' : 'secondary'
            ));
            tr.appendChild(statusTd);

            var opTd = document.createElement('td');
            opTd.className = 'text-end';
            var wrap = document.createElement('div');
            wrap.className = 'd-inline-flex gap-1 flex-wrap justify-content-end';
            wrap.appendChild(actionButton('改阈值', 'btn-outline-secondary', function () {
                openEdit(rule, 'cond');
            }));
            wrap.appendChild(actionButton('改文案', 'btn-outline-secondary', function () {
                openEdit(rule, 'message');
            }));
            wrap.appendChild(actionButton(rule.enabled === 1 ? '停用' : '启用', 'btn-outline-primary', function () {
                updateEnabled(rule, rule.enabled === 1 ? 0 : 1);
            }));
            opTd.appendChild(wrap);
            tr.appendChild(opTd);

            ruleBody.appendChild(tr);
        });
    }

    function openEdit(rule, field) {
        currentCode = rule.code;
        editCodeValue.value = rule.code;
        editField.value = field;
        editCode.textContent = rule.code;

        if (field === 'cond') {
            editLabel.textContent = '阈值 cond';
            editValueLabel.textContent = '阈值 JSON 对象';
            editValue.value = rule.cond || '{}';
            editHint.textContent = '必须是合法 JSON 对象；不执行表达式，不接受可执行脚本。';
        } else {
            editLabel.textContent = '提示文案';
            editValueLabel.textContent = '展示文案';
            editValue.value = rule.messageTemplate || '';
            editHint.textContent = '非空白，最多 500 字；仅作展示，不影响引擎判定。';
        }
        editModal.show();
    }

    function saveEdit() {
        var field = editField.value;
        var value = editValue.value;
        var code = currentCode;
        var url;
        var body;

        if (field === 'cond') {
            try {
                var parsed = JSON.parse(value);
                if (!parsed || Array.isArray(parsed) || typeof parsed !== 'object') {
                    throw new Error('not object');
                }
            } catch (e) {
                showAlert('阈值必须是合法 JSON 对象', 'danger');
                return;
            }
            url = '/admin/api/compat-rules/' + encodeURIComponent(code) + '/cond';
            body = { cond: value };
        } else {
            if (!value || !value.trim()) {
                showAlert('提示文案不能为空', 'danger');
                return;
            }
            if (value.length > 500) {
                showAlert('提示文案不能超过 500 字', 'danger');
                return;
            }
            url = '/admin/api/compat-rules/' + encodeURIComponent(code) + '/message';
            body = { messageTemplate: value };
        }

        request(url, { method: 'PUT', body: JSON.stringify(body) }).then(function () {
            editModal.hide();
            showAlert('已保存 ' + code + ' 的配置', 'success');
            loadRules();
        }).catch(handleError);
    }

    function updateEnabled(rule, enabled) {
        request('/admin/api/compat-rules/' + encodeURIComponent(rule.code) + '/enabled', {
            method: 'PUT',
            body: JSON.stringify({ enabled: enabled })
        }).then(function () {
            showAlert('已更新 ' + rule.code + ' 的启停状态', 'success');
            loadRules();
        }).catch(handleError);
    }

    function resetPartForm() {
        partSlot.value = 'CPU';
        partCategory.value = '';
        partQty.value = '1';
        partPerf.value = '';
        partTags.value = '';
    }

    function renderParts() {
        selectedBody.textContent = '';
        if (!parts.length) {
            selectedWrap.classList.add('d-none');
            return;
        }
        selectedWrap.classList.remove('d-none');
        parts.forEach(function (part, index) {
            var tr = document.createElement('tr');
            tr.appendChild(cell(part.slot));
            tr.appendChild(cell(part.category || part.slot));
            tr.appendChild(codeCell(part.compatTags));
            tr.appendChild(cell(part.perfScore == null ? '—' : part.perfScore));
            tr.appendChild(cell(part.qty));
            var opTd = document.createElement('td');
            opTd.className = 'text-end';
            opTd.appendChild(actionButton('移除', 'btn-outline-danger', function () {
                parts.splice(index, 1);
                renderParts();
            }));
            tr.appendChild(opTd);
            selectedBody.appendChild(tr);
        });
    }

    function renderResults(results) {
        resultBody.textContent = '';
        (results || []).forEach(function (result) {
            var tr = document.createElement('tr');
            tr.appendChild(cell(result.ruleCode));
            var levelTd = document.createElement('td');
            levelTd.appendChild(badge(
                result.level,
                result.level === 'BLOCK' ? 'danger' : (result.level === 'WARN' ? 'warning' : 'success')
            ));
            tr.appendChild(levelTd);
            tr.appendChild(cell(result.message));
            resultBody.appendChild(tr);
        });
        previewResult.classList.remove('d-none');
    }

    partForm.addEventListener('submit', function (event) {
        event.preventDefault();
        var slot = partSlot.value;
        if (parts.some(function (part) { return part.slot === slot; })) {
            showAlert('该槽位已添加，请先移除后再添加', 'warning');
            return;
        }
        var tags = partTags.value.trim() || '{}';
        try {
            var parsed = JSON.parse(tags);
            if (!parsed || Array.isArray(parsed) || typeof parsed !== 'object') {
                throw new Error('not object');
            }
        } catch (e) {
            showAlert('兼容标签必须是合法 JSON 对象', 'danger');
            return;
        }
        var perfRaw = partPerf.value.trim();
        parts.push({
            slot: slot,
            category: partCategory.value.trim() || slot,
            compatTags: tags,
            perfScore: perfRaw === '' ? null : Number(perfRaw),
            qty: Math.max(1, Number(partQty.value) || 1)
        });
        renderParts();
        resetPartForm();
    });

    clearBtn.addEventListener('click', function () {
        parts = [];
        renderParts();
        previewResult.classList.add('d-none');
        resultBody.textContent = '';
    });

    previewBtn.addEventListener('click', function () {
        if (!parts.length) {
            showAlert('请先添加至少一个配件', 'warning');
            return;
        }
        var selected = {};
        var quantities = {};
        parts.forEach(function (part) {
            var hardware = {
                category: part.category,
                compatTags: part.compatTags
            };
            if (part.perfScore != null) {
                hardware.perfScore = part.perfScore;
            }
            selected[part.slot] = hardware;
            quantities[part.slot] = part.qty;
        });
        request('/admin/api/compat-rules/preview', {
            method: 'POST',
            body: JSON.stringify({ selected: selected, quantities: quantities })
        }).then(function (data) {
            renderResults(data);
            showAlert('试算完成，共 ' + ((data || []).length) + ' 条结果', 'success');
        }).catch(handleError);
    });

    editForm.addEventListener('submit', function (event) {
        event.preventDefault();
        saveEdit();
    });

    if (window.bootstrap && editModalEl) {
        editModal = new window.bootstrap.Modal(editModalEl);
    }

    resetPartForm();
    renderParts();
    loadRules();
})();
