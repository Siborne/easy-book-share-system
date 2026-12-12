(function () {
    'use strict';

    var dialog = document.querySelector('[data-confirm-dialog]');
    if (!dialog || typeof dialog.showModal !== 'function') {
        return;
    }

    var titleNode = dialog.querySelector('[data-confirm-title]');
    var messageNode = dialog.querySelector('[data-confirm-message]');
    var extraField = dialog.querySelector('[data-confirm-extra-field]');
    var extraLabel = dialog.querySelector('[data-confirm-extra-label]');
    var extraNode = dialog.querySelector('[data-confirm-extra]');
    var submit = dialog.querySelector('[data-confirm-submit]');
    var pendingForm = null;

    function open(form) {
        pendingForm = form;
        titleNode.textContent = form.getAttribute('data-confirm-title') || '确认操作';
        messageNode.textContent = form.getAttribute('data-confirm') || '该操作不可撤销，确定继续吗？';
        submit.textContent = form.getAttribute('data-confirm-submit') || '确定';
        submit.className = 'btn ' + (form.getAttribute('data-confirm-danger') === 'true'
            ? 'btn-danger' : 'btn-primary');

        var extraName = form.getAttribute('data-confirm-extra');
        if (extraName) {
            var source = form.querySelector('[name="' + extraName + '"]');
            extraField.hidden = false;
            extraLabel.textContent = form.getAttribute('data-confirm-extra-label') || '原因';
            extraNode.placeholder = form.getAttribute('data-confirm-extra-placeholder') || '';
            extraNode.required = form.getAttribute('data-confirm-extra-required') === 'true';
            extraNode.value = source ? source.value : '';
            extraNode.setAttribute('data-target', extraName);
        } else {
            extraField.hidden = true;
            extraNode.value = '';
            extraNode.removeAttribute('data-target');
        }
        dialog.showModal();
        if (extraName) {
            extraNode.focus();
        }
    }

    function close() {
        pendingForm = null;
        dialog.close();
    }

    // 表单带 data-confirm 时拦截提交，先弹确认窗；确认后再真正提交。
    document.addEventListener('submit', function (event) {
        var form = event.target;
        if (!form.matches || !form.matches('form[data-confirm]') || form.dataset.confirmed === '1') {
            return;
        }
        event.preventDefault();
        open(form);
    }, true);

    // 弹窗里有多个取消入口（右上角 × 与底部「取消」），必须逐个绑定。
    Array.prototype.forEach.call(dialog.querySelectorAll('[data-confirm-cancel]'), function (node) {
        node.addEventListener('click', function (event) {
            event.preventDefault();
            close();
        });
    });
    dialog.querySelector('[data-confirm-submit]').addEventListener('click', function () {
        if (!pendingForm) {
            close();
            return;
        }
        if (extraNode.required && !extraNode.value.trim()) {
            extraNode.reportValidity();
            return;
        }
        var target = extraNode.getAttribute('data-target');
        if (target) {
            var field = pendingForm.querySelector('[name="' + target + '"]');
            if (field) {
                field.value = extraNode.value.trim();
            }
        }
        pendingForm.dataset.confirmed = '1';
        pendingForm.submit();
    });

    dialog.addEventListener('cancel', function (event) {
        event.preventDefault();
        close();
    });

    dialog.addEventListener('click', function (event) {
        if (event.target === dialog) {
            close();
        }
    });

    // 供其他脚本主动唤起，例如借阅监管页把「关闭原因」一起带进弹窗。
    window.confirmDialog = {
        open: function (form) {
            if (form) {
                open(form);
            }
        }
    };

})();
