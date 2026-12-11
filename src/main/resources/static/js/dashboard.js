(function () {
    'use strict';

    var charts = [];

    function emptyOption(text) {
        return {
            title: {
                text: text,
                left: 'center',
                top: 'middle',
                textStyle: {color: '#8a94a6', fontSize: 13, fontWeight: 'normal'}
            }
        };
    }

    function buildOption(type, data) {
        if (!data || data.length === 0) {
            return emptyOption('暂无数据');
        }
        var names = data.map(function (d) { return d.name; });
        var values = data.map(function (d) { return d.value; });
        if (type === 'pie') {
            return {
                tooltip: {trigger: 'item'},
                legend: {bottom: 0, type: 'scroll'},
                series: [{
                    type: 'pie',
                    radius: ['40%', '66%'],
                    center: ['50%', '45%'],
                    data: data,
                    label: {formatter: '{b}: {c}'}
                }]
            };
        }
        if (type === 'line') {
            return {
                tooltip: {trigger: 'axis'},
                grid: {left: 40, right: 20, top: 20, bottom: 40},
                xAxis: {type: 'category', data: names},
                yAxis: {type: 'value', minInterval: 1},
                series: [{type: 'line', smooth: true, areaStyle: {}, data: values}]
            };
        }
        return {
            tooltip: {trigger: 'axis'},
            grid: {left: 50, right: 20, top: 20, bottom: 60},
            xAxis: {type: 'category', data: names, axisLabel: {interval: 0, rotate: 25}},
            yAxis: {type: 'value', minInterval: 1},
            series: [{type: 'bar', data: values, barMaxWidth: 36}]
        };
    }

    function render(box, option) {
        var chart = window.echarts.init(box);
        chart.setOption(option);
        charts.push(chart);
    }

    function fail(box) {
        box.innerHTML = '<p class="chart-error">加载失败，点击重试</p>';
        box.addEventListener('click', function () {
            load(box);
        }, {once: true});
    }

    function load(box) {
        box.innerHTML = '';
        var type = box.getAttribute('data-type');
        fetch(box.getAttribute('data-url'), {headers: {'X-Requested-With': 'XMLHttpRequest'}})
            .then(function (resp) {
                if (!resp.ok) {
                    throw new Error('HTTP ' + resp.status);
                }
                return resp.json();
            })
            .then(function (body) {
                if (!body || body.code !== 200) {
                    throw new Error('业务失败');
                }
                render(box, buildOption(type, body.data));
            })
            .catch(function () {
                fail(box);
            });
    }

    document.querySelectorAll('.chart-box').forEach(load);

    function loadOverview() {
        fetch('/admin/chart/overview', {headers: {'X-Requested-With': 'XMLHttpRequest'}})
            .then(function (resp) {
                return resp.ok ? resp.json() : null;
            })
            .then(function (body) {
                if (!body || body.code !== 200 || !body.data) {
                    return;
                }
                Object.keys(body.data).forEach(function (key) {
                    var node = document.querySelector('[data-stat="' + key + '"]');
                    if (node) {
                        node.textContent = body.data[key];
                    }
                });
            })
            .catch(function () {
                // 数字加载失败时保留占位符，不影响图表
            });
    }

    loadOverview();

    var timer = null;
    window.addEventListener('resize', function () {
        clearTimeout(timer);
        timer = setTimeout(function () {
            charts.forEach(function (chart) { chart.resize(); });
        }, 200);
    });
})();
