/**
 * 方案广场页交互（B07）。
 *
 * 职责：公开只读浏览用户攒机方案，调用 GET /api/plaza 获取分页结果，
 * 提供来源/价格筛选与翻页，卡片跳转 B04 的 /share/{shareCode} 只读详情。
 * 计价与可见范围完全由服务端决定，前端只做展示与参数透传。
 */
(function () {
    'use strict';

    var PAGE_SIZE = 12;

    var sourceFilter = document.getElementById('plazaSource');
    var minPriceInput = document.getElementById('plazaMinPrice');
    var maxPriceInput = document.getElementById('plazaMaxPrice');
    var applyBtn = document.getElementById('plazaApply');
    var resetBtn = document.getElementById('plazaReset');
    var results = document.getElementById('plazaResults');
    var pager = document.getElementById('plazaPager');
    var prevBtn = document.getElementById('plazaPrev');
    var nextBtn = document.getElementById('plazaNext');
    var pageInfo = document.getElementById('plazaPageInfo');

    if (!results) {
        return;
    }

    var page = 1;
    var totalPages = 0;
    var requestSeq = 0;

    function sourceLabel(code) {
        return code === 'AI' ? 'AI 生成' : '手工攒机';
    }

    function priceText(value) {
        if (value == null) {
            return '—';
        }
        return '¥' + Number(value).toFixed(2);
    }

    function timeText(value) {
        return value ? String(value).replace('T', ' ') : '';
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

    function buildQuery() {
        var params = new URLSearchParams();
        var source = sourceFilter ? sourceFilter.value : '';
        if (source) {
            params.set('source', source);
        }
        var min = minPriceInput ? minPriceInput.value.trim() : '';
        if (min) {
            params.set('minPrice', min);
        }
        var max = maxPriceInput ? maxPriceInput.value.trim() : '';
        if (max) {
            params.set('maxPrice', max);
        }
        params.set('page', String(page));
        params.set('size', String(PAGE_SIZE));
        return params.toString();
    }

    function updatePager(total) {
        if (!pager) {
            return;
        }
        if (totalPages > 1) {
            pager.classList.remove('d-none');
            if (pageInfo) {
                pageInfo.textContent = '第 ' + page + ' / ' + totalPages + ' 页' + (total != null ? ' · 共 ' + total + ' 套' : '');
            }
            if (prevBtn) {
                prevBtn.disabled = page <= 1;
            }
            if (nextBtn) {
                nextBtn.disabled = page >= totalPages;
            }
        } else {
            pager.classList.add('d-none');
        }
    }

    function render(data) {
        var items = data.items || [];
        if (!items.length) {
            results.innerHTML = '<div class="text-muted small">没有符合条件的公开方案，试试调整筛选条件。</div>';
            totalPages = 0;
            updatePager();
            return;
        }

        var html = '<div class="row g-3">';
        items.forEach(function (item) {
            var shareUrl = '/share/' + encodeURIComponent(item.shareCode || '');
            html += '<div class="col-12 col-md-6 col-xl-4">'
                + '<div class="card h-100">'
                + '<div class="card-body">'
                + '<div class="d-flex justify-content-between align-items-start gap-2">'
                + '<h5 class="card-title h6 mb-1">' + escapeHtml(item.title) + '</h5>'
                + '<span class="badge text-bg-secondary">' + escapeHtml(sourceLabel(item.source)) + '</span>'
                + '</div>'
                + '<div class="fs-5 fw-bold text-primary">' + escapeHtml(priceText(item.totalPrice)) + '</div>'
                + '<div class="small text-muted">更新于 ' + escapeHtml(timeText(item.updatedAt)) + '</div>'
                + '</div>'
                + '<div class="card-footer d-flex justify-content-between align-items-center">'
                + '<a class="btn btn-sm btn-outline-primary" href="' + shareUrl + '">查看详情</a>'
                + '<code class="small">' + escapeHtml(item.shareCode) + '</code>'
                + '</div>'
                + '</div>'
                + '</div>';
        });
        html += '</div>';
        results.innerHTML = html;

        page = data.page || 1;
        totalPages = data.totalPages || 0;
        updatePager(data.total);
    }

    function load() {
        var seq = ++requestSeq;
        results.innerHTML = '<div class="text-muted small">加载中…</div>';
        fetch('/api/plaza?' + buildQuery(), { headers: { 'Accept': 'application/json' } })
            .then(function (resp) { return resp.json(); })
            .then(function (body) {
                if (seq !== requestSeq) {
                    return;
                }
                if (body.code !== 0 || !body.data) {
                    results.innerHTML = '<div class="alert alert-danger small">查询失败：'
                        + escapeHtml(body.message || '未知错误') + '</div>';
                    return;
                }
                render(body.data);
            })
            .catch(function () {
                if (seq !== requestSeq) {
                    return;
                }
                results.innerHTML = '<div class="alert alert-danger small">查询失败，请稍后重试。</div>';
            });
    }

    function applyFilters() {
        page = 1;
        load();
    }

    function init() {
        if (applyBtn) {
            applyBtn.addEventListener('click', applyFilters);
        }
        if (resetBtn) {
            resetBtn.addEventListener('click', function () {
                if (sourceFilter) {
                    sourceFilter.value = '';
                }
                if (minPriceInput) {
                    minPriceInput.value = '';
                }
                if (maxPriceInput) {
                    maxPriceInput.value = '';
                }
                applyFilters();
            });
        }
        if (prevBtn) {
            prevBtn.addEventListener('click', function () {
                if (page > 1) {
                    page--;
                    load();
                }
            });
        }
        if (nextBtn) {
            nextBtn.addEventListener('click', function () {
                if (page < totalPages) {
                    page++;
                    load();
                }
            });
        }
        load();
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', init);
    } else {
        init();
    }
})();
