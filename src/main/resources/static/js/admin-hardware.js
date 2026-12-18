/**
 * 后台硬件库管理页面交互（H05）。
 * 与后端契约见 HardwareAdminApi / HardwareAdminView / HardwareUpsertRequest。
 */
(function () {
    'use strict';

    /** 与 HardwareFieldDictionary.requiredCompatKeys() 保持一致，仅用于表单提示；服务端才是校验权威。 */
    var REQUIRED_KEYS = {
        CPU: ['socket', 'tdp'],
        MOTHERBOARD: ['socket', 'memoryType', 'formFactor', 'm2Slots'],
        RAM: ['memoryType', 'capacityGb'],
        GPU: ['lengthMm', 'tdp', 'powerConnector8pinCount'],
        SSD: ['interface'],
        PSU: ['wattage', 'pcie8pinCount'],
        CASE: ['supportedFormFactors', 'maxGpuLengthMm', 'maxCoolerHeightMm'],
        COOLER: ['supportedSockets', 'heightMm'],
        MONITOR: ['resolution']
    };

    var rows = [];
    var editModal = null;

    var pageAlert = document.getElementById('pageAlert');
    var filterForm = document.getElementById('filterForm');
    var filterCategory = document.getElementById('filterCategory');
    var filterStatus = document.getElementById('filterStatus');
    var filterKeyword = document.getElementById('filterKeyword');
    var resetBtn = document.getElementById('resetBtn');
    var createBtn = document.getElementById('createBtn');
    var countText = document.getElementById('countText');
    var hardwareTable = document.getElementById('hardwareTable');
    var hardwareBody = document.getElementById('hardwareBody');
    var emptyState = document.getElementById('emptyState');
    var editModalEl = document.getElementById('editModal');
    var editForm = document.getElementById('editForm');
    var editTitle = document.getElementById('editTitle');
    var editId = document.getElementById('editId');
    var editCategory = document.getElementById('editCategory');
    var editBrand = document.getElementById('editBrand');
    var editModel = document.getElementById('editModel');
    var editPerfScore = document.getElementById('editPerfScore');
    var editRefPrice = document.getElementById('editRefPrice');
    var editStatus = document.getElementById('editStatus');
    var editParams = document.getElementById('editParams');
    var editCompatTags = document.getElementById('editCompatTags');
    var compatHint = document.getElementById('compatHint');
    var aliasSection = document.getElementById('aliasSection');
    var aliasList = document.getElementById('aliasList');
    var aliasInput = document.getElementById('aliasInput');
    var aliasAddBtn = document.getElementById('aliasAddBtn');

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

    function formatPrice(value) {
        if (value == null) {
            return '—';
        }
        return '¥' + Number(value).toFixed(2);
    }

    function formatTime(value) {
        if (!value) {
            return '—';
        }
        return String(value).replace('T', ' ').slice(0, 19);
    }

    function loadList() {
        var params = [];
        if (filterCategory.value) {
            params.push('category=' + encodeURIComponent(filterCategory.value));
        }
        if (filterStatus.value !== '') {
            params.push('status=' + encodeURIComponent(filterStatus.value));
        }
        if (filterKeyword.value.trim()) {
            params.push('keyword=' + encodeURIComponent(filterKeyword.value.trim()));
        }
        var url = '/admin/api/hardware' + (params.length ? '?' + params.join('&') : '');
        request(url).then(function (data) {
            rows = data || [];
            renderList();
        }).catch(handleError);
    }

    function renderList() {
        hardwareBody.textContent = '';
        countText.textContent = '共 ' + rows.length + ' 条';
        if (!rows.length) {
            hardwareTable.classList.add('d-none');
            emptyState.classList.remove('d-none');
            return;
        }
        emptyState.classList.add('d-none');
        hardwareTable.classList.remove('d-none');

        rows.forEach(function (row) {
            var tr = document.createElement('tr');
            tr.appendChild(cell(row.id));
            tr.appendChild(cell(row.categoryLabel || row.category));
            tr.appendChild(cell(row.brand));
            tr.appendChild(cell(row.model));
            tr.appendChild(cell(row.perfScore == null ? '—' : row.perfScore));
            tr.appendChild(cell(formatPrice(row.refPrice)));

            var statusTd = document.createElement('td');
            statusTd.appendChild(badge(
                row.status === 1 ? '在售' : '下架',
                row.status === 1 ? 'success' : 'secondary'
            ));
            tr.appendChild(statusTd);
            tr.appendChild(cell(formatTime(row.updatedAt)));

            var opTd = document.createElement('td');
            opTd.className = 'text-end';
            var wrap = document.createElement('div');
            wrap.className = 'd-inline-flex gap-1 flex-wrap justify-content-end';
            wrap.appendChild(actionButton('编辑', 'btn-outline-secondary', function () {
                openEdit(row);
            }));
            wrap.appendChild(actionButton(row.status === 1 ? '下架' : '上架', 'btn-outline-primary', function () {
                updateStatus(row, row.status === 1 ? 0 : 1);
            }));
            wrap.appendChild(actionButton('删除', 'btn-outline-danger', function () {
                removeRow(row);
            }));
            opTd.appendChild(wrap);
            tr.appendChild(opTd);

            hardwareBody.appendChild(tr);
        });
    }

    function updateCompatHint() {
        var keys = REQUIRED_KEYS[editCategory.value] || [];
        compatHint.textContent = '必填键：' + keys.join('、')
            + '；supportedFormFactors / supportedSockets 必须是非空数组，其余为数值或字符串。';
    }

    function openCreate() {
        editTitle.textContent = '新增型号';
        editId.value = '';
        editCategory.value = 'CPU';
        editBrand.value = '';
        editModel.value = '';
        editPerfScore.value = '';
        editRefPrice.value = '';
        editStatus.value = '1';
        editParams.value = '';
        editCompatTags.value = '';
        aliasSection.classList.add('d-none');
        aliasList.textContent = '';
        aliasInput.value = '';
        updateCompatHint();
        editModal.show();
    }

    function openEdit(row) {
        editTitle.textContent = '编辑型号 #' + row.id;
        editId.value = row.id;
        editCategory.value = row.category;
        editBrand.value = row.brand || '';
        editModel.value = row.model || '';
        editPerfScore.value = row.perfScore == null ? '' : row.perfScore;
        editRefPrice.value = row.refPrice == null ? '' : row.refPrice;
        editStatus.value = String(row.status);
        editParams.value = row.params || '';
        editCompatTags.value = row.compatTags || '';
        aliasSection.classList.remove('d-none');
        aliasInput.value = '';
        loadAliases(row.id);
        updateCompatHint();
        editModal.show();
    }

    function loadAliases(id) {
        request('/admin/api/hardware/' + encodeURIComponent(id) + '/aliases').then(function (rows) {
            renderAliases(rows || []);
        }).catch(handleError);
    }

    function renderAliases(list) {
        aliasList.textContent = '';
        if (!list.length) {
            var empty = document.createElement('span');
            empty.className = 'text-muted small';
            empty.textContent = '暂无别名';
            aliasList.appendChild(empty);
            return;
        }
        list.forEach(function (item) {
            var chip = document.createElement('span');
            chip.className = 'badge text-bg-light border d-inline-flex align-items-center gap-2 py-2';
            var text = document.createElement('span');
            text.textContent = item.alias;
            chip.appendChild(text);

            var remove = document.createElement('button');
            remove.type = 'button';
            remove.className = 'btn-close';
            remove.style.fontSize = '0.6rem';
            remove.setAttribute('aria-label', '删除别名');
            remove.addEventListener('click', function () {
                deleteAlias(item);
            });
            chip.appendChild(remove);
            aliasList.appendChild(chip);
        });
    }

    function addAlias() {
        var id = editId.value;
        var value = aliasInput.value.trim();
        if (!id) {
            showAlert('请先保存型号再添加别名', 'warning');
            return;
        }
        if (!value) {
            showAlert('请输入别名', 'warning');
            return;
        }
        request('/admin/api/hardware/' + encodeURIComponent(id) + '/aliases', {
            method: 'POST',
            body: JSON.stringify({ alias: value })
        }).then(function (data) {
            aliasInput.value = '';
            showAlert('已添加别名「' + data.alias + '」', 'success');
            loadAliases(id);
        }).catch(handleError);
    }

    function deleteAlias(item) {
        var id = editId.value;
        request('/admin/api/hardware/' + encodeURIComponent(id) + '/aliases/'
            + encodeURIComponent(item.id), { method: 'DELETE' }).then(function () {
            showAlert('已删除别名「' + item.alias + '」', 'success');
            loadAliases(id);
        }).catch(handleError);
    }

    function isJsonObject(raw) {
        try {
            var parsed = JSON.parse(raw);
            return parsed !== null && !Array.isArray(parsed) && typeof parsed === 'object';
        } catch (e) {
            return false;
        }
    }

    function saveEdit() {
        var paramsText = editParams.value.trim();
        var compatText = editCompatTags.value.trim();

        if (paramsText && !isJsonObject(paramsText)) {
            showAlert('参数必须是合法 JSON 对象', 'danger');
            return;
        }
        if (!compatText) {
            showAlert('兼容标签不能为空，必须是 JSON 对象', 'danger');
            return;
        }
        if (!isJsonObject(compatText)) {
            showAlert('兼容标签必须是合法 JSON 对象', 'danger');
            return;
        }

        var payload = {
            category: editCategory.value,
            brand: editBrand.value.trim(),
            model: editModel.value.trim(),
            params: paramsText || null,
            compatTags: compatText,
            perfScore: editPerfScore.value === '' ? null : Number(editPerfScore.value),
            refPrice: editRefPrice.value === '' ? null : Number(editRefPrice.value),
            status: Number(editStatus.value)
        };
        var id = editId.value;
        var url = id ? '/admin/api/hardware/' + encodeURIComponent(id) : '/admin/api/hardware';
        var method = id ? 'PUT' : 'POST';

        request(url, { method: method, body: JSON.stringify(payload) }).then(function (data) {
            editModal.hide();
            showAlert('已保存「' + data.brand + ' ' + data.model + '」', 'success');
            loadList();
        }).catch(handleError);
    }

    function updateStatus(row, status) {
        request('/admin/api/hardware/' + encodeURIComponent(row.id) + '/status', {
            method: 'PUT',
            body: JSON.stringify({ status: status })
        }).then(function () {
            showAlert('已' + (status === 1 ? '上架' : '下架') + '「' + row.brand + ' ' + row.model + '」', 'success');
            loadList();
        }).catch(handleError);
    }

    function removeRow(row) {
        var ok = window.confirm('确认删除「' + row.brand + ' ' + row.model + '」？\n'
            + '有报价、方案或别名引用的型号不能删除，会提示改为下架。');
        if (!ok) {
            return;
        }
        request('/admin/api/hardware/' + encodeURIComponent(row.id), { method: 'DELETE' }).then(function () {
            showAlert('已删除「' + row.brand + ' ' + row.model + '」', 'success');
            loadList();
        }).catch(handleError);
    }

    filterForm.addEventListener('submit', function (event) {
        event.preventDefault();
        loadList();
    });

    resetBtn.addEventListener('click', function () {
        filterCategory.value = '';
        filterStatus.value = '';
        filterKeyword.value = '';
        loadList();
    });

    createBtn.addEventListener('click', openCreate);
    aliasAddBtn.addEventListener('click', addAlias);
    aliasInput.addEventListener('keydown', function (event) {
        if (event.key === 'Enter') {
            event.preventDefault();
            addAlias();
        }
    });
    editCategory.addEventListener('change', updateCompatHint);
    editForm.addEventListener('submit', function (event) {
        event.preventDefault();
        saveEdit();
    });

    if (window.bootstrap && editModalEl) {
        editModal = new window.bootstrap.Modal(editModalEl);
    }

    updateCompatHint();
    loadList();
})();
