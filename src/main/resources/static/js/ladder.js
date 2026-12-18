/**
 * 性能天梯图页面交互（P04）。
 * 数据契约见 LadderApi / LadderView / LadderRow；价格口径由后端 PricingService 统一给出。
 */
(function () {
    'use strict';

    var CATEGORIES = [
        {code: 'CPU', label: '处理器'},
        {code: 'MOTHERBOARD', label: '主板'},
        {code: 'RAM', label: '内存'},
        {code: 'GPU', label: '显卡'},
        {code: 'SSD', label: '固态硬盘'},
        {code: 'PSU', label: '电源'},
        {code: 'CASE', label: '机箱'},
        {code: 'COOLER', label: '散热器'},
        {code: 'MONITOR', label: '显示器'}
    ];

    var TIER_BAR = {1: 'bg-success', 2: 'bg-primary', 3: 'bg-warning', 4: 'bg-secondary', 0: 'bg-secondary'};
    var TIER_BADGE = {1: 'text-bg-success', 2: 'text-bg-primary', 3: 'text-bg-warning', 4: 'text-bg-secondary', 0: 'text-bg-light border'};
    var PLATFORM_LABELS = {JD: '京东', TAOBAO: '淘宝', PDD: '拼多多'};

    var state = new URLSearchParams(window.location.search);
    var rowsBox = document.getElementById('rows');
    var emptyBox = document.getElementById('empty');
    var errorBox = document.getElementById('error');
    var summary = document.getElementById('summary');
    var tabs = document.getElementById('categoryTabs');
    var sidePanel = document.getElementById('sidePanel');
    var sideTier = document.getElementById('sideTier');

    function money(value) {
        return '¥ ' + Number(value).toLocaleString('zh-CN', {
            minimumFractionDigits: 2,
            maximumFractionDigits: 2
        });
    }

    function priceNote(row) {
        if (row.priceStatus === 'REFERENCE_PRICE') {
            return '参考价，价格可能已变动';
        }
        if (row.priceStatus === 'UNAVAILABLE') {
            return '暂无报价';
        }
        return '';
    }

    function renderTabs() {
        tabs.textContent = '';
        var current = state.get('category') || 'CPU';
        CATEGORIES.forEach(function (item) {
            var li = document.createElement('li');
            li.className = 'nav-item';
            var link = document.createElement('a');
            link.className = 'nav-link py-1 px-3' + (current === item.code ? ' active' : '');
            link.href = '#';
            link.textContent = item.label;
            link.addEventListener('click', function (event) {
                event.preventDefault();
                state.set('category', item.code);
                var query = state.toString();
                window.history.replaceState(null, '', window.location.pathname + (query ? '?' + query : ''));
                renderTabs();
                load();
            });
            li.appendChild(link);
            tabs.appendChild(li);
        });
    }

    function renderSide(row) {
        sidePanel.textContent = '';
        sideTier.textContent = row.tierLabel;

        var title = document.createElement('h2');
        title.className = 'h6 mb-1';
        title.textContent = row.brand + ' ' + row.model;
        sidePanel.appendChild(title);

        var score = document.createElement('div');
        score.className = 'small text-muted mb-2';
        score.textContent = row.perfScore == null ? '性能分 未评分' : '性能分 ' + row.perfScore;
        sidePanel.appendChild(score);

        var list = document.createElement('ul');
        list.className = 'list-unstyled small mb-3';
        if (!row.keyParams || !row.keyParams.length) {
            var none = document.createElement('li');
            none.className = 'text-muted';
            none.textContent = '暂无关键参数';
            list.appendChild(none);
        } else {
            row.keyParams.forEach(function (param) {
                var li = document.createElement('li');
                li.className = 'd-flex justify-content-between border-bottom py-1';
                var label = document.createElement('span');
                label.className = 'text-muted';
                label.textContent = param.label;
                var value = document.createElement('span');
                value.textContent = param.value;
                li.appendChild(label);
                li.appendChild(value);
                list.appendChild(li);
            });
        }
        sidePanel.appendChild(list);

        var priceLine = document.createElement('div');
        priceLine.className = 'd-flex justify-content-between align-items-center';
        var priceLabel = document.createElement('span');
        priceLabel.className = 'small text-muted';
        priceLabel.textContent = '当前最低价';
        var priceValue = document.createElement('span');
        priceValue.className = 'fw-semibold';
        priceValue.textContent = row.price == null ? '暂无报价' : money(row.price);
        priceLine.appendChild(priceLabel);
        priceLine.appendChild(priceValue);
        sidePanel.appendChild(priceLine);

        if (row.platform) {
            var platform = document.createElement('div');
            platform.className = 'small text-muted';
            platform.textContent = '来源：' + (PLATFORM_LABELS[row.platform] || row.platform);
            sidePanel.appendChild(platform);
        }
        var note = priceNote(row);
        if (note) {
            var noteLine = document.createElement('div');
            noteLine.className = 'small ' + (row.priceStatus === 'REFERENCE_PRICE' ? 'text-warning-emphasis' : 'text-muted');
            noteLine.textContent = note;
            sidePanel.appendChild(noteLine);
        }

        var detail = document.createElement('a');
        detail.className = 'btn btn-sm btn-outline-primary mt-3 w-100';
        detail.href = '/hardware/' + row.id;
        detail.textContent = '查看详情';
        sidePanel.appendChild(detail);
    }

    function renderRow(row, rank) {
        var card = document.createElement('div');
        card.className = 'card';
        card.tabIndex = 0;
        card.setAttribute('role', 'button');
        card.setAttribute('aria-label', row.brand + ' ' + row.model);

        var body = document.createElement('div');
        body.className = 'card-body py-2';

        var head = document.createElement('div');
        head.className = 'd-flex justify-content-between align-items-center gap-2';

        var left = document.createElement('div');
        left.className = 'text-truncate';
        var rankBadge = document.createElement('span');
        rankBadge.className = 'badge text-bg-light border me-1';
        rankBadge.textContent = String(rank);
        left.appendChild(rankBadge);

        var link = document.createElement('a');
        link.href = '/hardware/' + row.id;
        link.className = 'fw-semibold text-reset';
        link.textContent = row.brand + ' ' + row.model;
        left.appendChild(link);

        var tierBadge = document.createElement('span');
        tierBadge.className = 'badge ms-2 ' + (TIER_BADGE[row.tier] || TIER_BADGE[0]);
        tierBadge.textContent = row.tierLabel;
        left.appendChild(tierBadge);
        head.appendChild(left);

        var right = document.createElement('div');
        right.className = 'text-end small text-nowrap';
        var price = document.createElement('span');
        price.className = 'fw-semibold';
        price.textContent = row.price == null ? '暂无报价' : money(row.price);
        right.appendChild(price);
        if (row.platform) {
            var platform = document.createElement('span');
            platform.className = 'badge text-bg-light border ms-1';
            platform.textContent = PLATFORM_LABELS[row.platform] || row.platform;
            right.appendChild(platform);
        }
        head.appendChild(right);
        body.appendChild(head);

        var progress = document.createElement('div');
        progress.className = 'progress mt-2';
        progress.style.height = '10px';
        progress.setAttribute('role', 'progressbar');
        progress.setAttribute('aria-valuemin', '0');
        progress.setAttribute('aria-valuemax', '100');
        progress.setAttribute('aria-valuenow', String(row.perfScore == null ? 0 : row.perfScore));
        var bar = document.createElement('div');
        bar.className = 'progress-bar ' + (TIER_BAR[row.tier] || TIER_BAR[0]);
        bar.style.width = Math.max(0, Math.min(100, row.perfScore == null ? 0 : row.perfScore)) + '%';
        progress.appendChild(bar);
        body.appendChild(progress);

        if (row.keyParams && row.keyParams.length) {
            var params = document.createElement('div');
            params.className = 'small text-muted mt-1';
            params.textContent = row.keyParams.map(function (param) {
                return param.label + ' ' + param.value;
            }).join(' · ');
            body.appendChild(params);
        }

        card.appendChild(body);
        card.addEventListener('mouseenter', function () { renderSide(row); });
        card.addEventListener('focus', function () { renderSide(row); });
        card.addEventListener('click', function () { renderSide(row); });
        rowsBox.appendChild(card);
    }

    function load() {
        errorBox.classList.add('d-none');
        emptyBox.classList.add('d-none');
        rowsBox.textContent = '';

        var category = state.get('category') || 'CPU';
        fetch('/api/ladder?category=' + encodeURIComponent(category), {credentials: 'same-origin'})
            .then(function (response) {
                return response.json().then(function (json) {
                    if (!response.ok || json.code !== 0) {
                        throw new Error(json.message || '请求失败');
                    }
                    return json.data;
                });
            })
            .then(function (view) {
                var rows = view.rows || [];
                summary.textContent = view.categoryLabel + ' · 共 ' + rows.length
                    + ' 款在售 · 按类目内性能分降序';
                if (!rows.length) {
                    emptyBox.classList.remove('d-none');
                    sidePanel.textContent = '';
                    sideTier.textContent = '';
                    var hint = document.createElement('p');
                    hint.className = 'text-muted small mb-0';
                    hint.textContent = '该类目暂无可展示的在售型号。';
                    sidePanel.appendChild(hint);
                    return;
                }
                rows.forEach(function (row, index) {
                    renderRow(row, index + 1);
                });
                renderSide(rows[0]);
            })
            .catch(function (error) {
                rowsBox.textContent = '';
                summary.textContent = '';
                errorBox.textContent = error.message;
                errorBox.classList.remove('d-none');
            });
    }

    renderTabs();
    load();
})();
