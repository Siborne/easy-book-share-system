(function () {
    'use strict';

    var root = document.querySelector('[data-notice-carousel]');
    if (!root) {
        return;
    }

    var slides = Array.prototype.slice.call(root.querySelectorAll('.notice-slide'));
    var dots = Array.prototype.slice.call(root.querySelectorAll('.notice-dot'));
    if (slides.length < 2) {
        return;
    }

    var index = 0;
    var timer = null;
    var INTERVAL = 5000;
    var paused = false;

    function show(next) {
        index = (next + slides.length) % slides.length;
        slides.forEach(function (slide, i) {
            slide.classList.toggle('is-active', i === index);
        });
        dots.forEach(function (dot, i) {
            dot.classList.toggle('is-active', i === index);
        });
    }

    function tick() {
        if (!paused && !document.hidden) {
            show(index + 1);
        }
    }

    function start() {
        stop();
        timer = setInterval(tick, INTERVAL);
    }

    function stop() {
        if (timer) {
            clearInterval(timer);
            timer = null;
        }
    }

    dots.forEach(function (dot, i) {
        dot.addEventListener('click', function () {
            show(i);
            start();
        });
    });

    root.addEventListener('mouseenter', function () { paused = true; });
    root.addEventListener('mouseleave', function () { paused = false; });
    root.addEventListener('focusin', function () { paused = true; });
    root.addEventListener('focusout', function () { paused = false; });

    if (window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
        return;
    }

    start();
})();
