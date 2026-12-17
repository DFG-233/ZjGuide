/**
 * 后台报价管理页面交互（P03）。
 * 与后端契约见 PriceAdminApi / PriceRecordRequest / PriceRecordView / PriceImportResult。
 */
(function () {
    'use strict';

    var PLATFORM_LABELS = { JD: '京东', TAOBAO: '淘宝', PDD: '拼多多' };

    var pageAlert = document.getElementById('pageAlert');
    var recordForm = document.getElementById('recordForm');
    var hwSelect = document.getElementById('hwSelect');
    var platform = document.getElementById('platform');
    var price = document.getElementById('price');
    var shop = document.getElementById('shop');
    var url = document.getElementById('url');
    var fetchedAt = document.getElementById('fetchedAt');
    var historyTable = document.getElementById('historyTable');
    var historyBody = document.getElementById('historyBody');
    var historyEmpty = document.getElementById('historyEmpty');
    var historyHint = document.getElementById('historyHint');
    var importForm = document.getElementById('importForm');
    var csvFile = document.getElementById('csvFile');
    var importResult = document.getElementById('importResult');
    var importSummary = document.getElementById('importSummary');
    var errorWrap = document.getElementById('errorWrap');
    var errorBody = document.getElementById('errorBody');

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

    function request(urlPath, options) {
        var opts = options || {};
        opts.credentials = 'same-origin';
        opts.headers = opts.headers || {};
        var isForm = typeof FormData !== 'undefined' && opts.body instanceof FormData;
        if (opts.body && !isForm) {
            opts.headers['Content-Type'] = 'application/json';
        }
        return fetch(urlPath, opts).then(function (resp) {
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

    function formatPrice(value) {
        return value == null ? '—' : '¥' + Number(value).toFixed(2);
    }

    function formatTime(value) {
        if (!value) {
            return '—';
        }
        return String(value).replace('T', ' ').slice(0, 19);
    }

    function loadHardware() {
        request('/admin/api/hardware').then(function (rows) {
            hwSelect.textContent = '';
            var placeholder = document.createElement('option');
            placeholder.value = '';
            placeholder.textContent = '请选择型号';
            hwSelect.appendChild(placeholder);
            (rows || []).forEach(function (row) {
                var option = document.createElement('option');
                option.value = row.id;
                option.textContent = '#' + row.id + ' ' + row.brand + ' ' + row.model
                    + (row.status === 1 ? '' : '（已下架）');
                hwSelect.appendChild(option);
            });
            if (rows && rows.length) {
                hwSelect.value = String(rows[0].id);
            }
            loadHistory();
        }).catch(handleError);
    }

    function loadHistory() {
        var hardwareId = hwSelect.value;
        historyBody.textContent = '';
        if (!hardwareId) {
            historyTable.classList.add('d-none');
            historyEmpty.classList.remove('d-none');
            historyEmpty.textContent = '请先选择型号。';
            historyHint.textContent = '选择型号后加载';
            return;
        }
        request('/admin/api/prices?hardwareId=' + encodeURIComponent(hardwareId)).then(function (rows) {
            var list = rows || [];
            historyHint.textContent = '共 ' + list.length + ' 条快照';
            if (!list.length) {
                historyTable.classList.add('d-none');
                historyEmpty.classList.remove('d-none');
                historyEmpty.textContent = '该型号暂无报价快照。';
                return;
            }
            historyEmpty.classList.add('d-none');
            historyTable.classList.remove('d-none');
            list.forEach(function (row) {
                var tr = document.createElement('tr');
                tr.appendChild(cell(PLATFORM_LABELS[row.platform] || row.platform));
                tr.appendChild(cell(formatPrice(row.price)));
                tr.appendChild(cell(row.shop || '—'));
                if (row.url) {
                    var linkTd = document.createElement('td');
                    var link = document.createElement('a');
                    link.href = row.url;
                    link.target = '_blank';
                    link.rel = 'noopener noreferrer';
                    link.textContent = '打开';
                    linkTd.appendChild(link);
                    tr.appendChild(linkTd);
                } else {
                    tr.appendChild(cell('—'));
                }
                tr.appendChild(cell(formatTime(row.fetchedAt)));
                tr.appendChild(cell(formatTime(row.expiresAt)));

                var statusTd = document.createElement('td');
                statusTd.appendChild(badge(
                    row.expired ? '已过期' : '现价',
                    row.expired ? 'secondary' : 'success'
                ));
                tr.appendChild(statusTd);
                historyBody.appendChild(tr);
            });
        }).catch(handleError);
    }

    function saveRecord() {
        var hardwareId = hwSelect.value;
        if (!hardwareId) {
            showAlert('请先选择型号', 'warning');
            return;
        }
        var payload = {
            hardwareId: Number(hardwareId),
            platform: platform.value,
            price: price.value === '' ? null : Number(price.value),
            shop: shop.value.trim() || null,
            url: url.value.trim() || null,
            fetchedAt: fetchedAt.value || null
        };
        request('/admin/api/prices', { method: 'POST', body: JSON.stringify(payload) }).then(function (data) {
            showAlert('已录入 ' + (PLATFORM_LABELS[data.platform] || data.platform)
                + ' 报价 ' + formatPrice(data.price), 'success');
            price.value = '';
            shop.value = '';
            url.value = '';
            fetchedAt.value = '';
            loadHistory();
        }).catch(handleError);
    }

    function renderImportResult(result) {
        importResult.classList.remove('d-none');
        importSummary.textContent = '共 ' + result.total + ' 行，成功 ' + result.success
            + ' 行，失败 ' + result.failed + ' 行。';
        importSummary.className = result.failed > 0 ? 'mb-2 text-danger' : 'mb-2 text-success';

        errorBody.textContent = '';
        var errors = result.errors || [];
        if (!errors.length) {
            errorWrap.classList.add('d-none');
            return;
        }
        errorWrap.classList.remove('d-none');
        errors.forEach(function (error) {
            var tr = document.createElement('tr');
            tr.appendChild(cell(error.line));
            tr.appendChild(cell(error.reason));
            var rawTd = cell(error.raw);
            rawTd.className = 'font-monospace small text-break';
            tr.appendChild(rawTd);
            errorBody.appendChild(tr);
        });
    }

    function importCsv() {
        var file = csvFile.files && csvFile.files[0];
        if (!file) {
            showAlert('请选择要导入的 CSV 文件', 'warning');
            return;
        }
        var formData = new FormData();
        formData.append('file', file);
        request('/admin/api/prices/import', { method: 'POST', body: formData }).then(function (result) {
            renderImportResult(result);
            showAlert('导入完成：成功 ' + result.success + ' 行，失败 ' + result.failed + ' 行',
                result.failed > 0 ? 'warning' : 'success');
            loadHistory();
        }).catch(handleError);
    }

    recordForm.addEventListener('submit', function (event) {
        event.preventDefault();
        saveRecord();
    });

    importForm.addEventListener('submit', function (event) {
        event.preventDefault();
        importCsv();
    });

    hwSelect.addEventListener('change', loadHistory);

    loadHardware();
})();
