(function () {
    'use strict';

    var dialog = document.querySelector('[data-admin-dialog]');
    if (!dialog || typeof dialog.showModal !== 'function') {
        return;
    }

    var form = dialog.querySelector('form');
    var heading = dialog.querySelector('[data-dialog-heading]');
    var submit = dialog.querySelector('[data-dialog-submit]');
    var fields = form.querySelectorAll('[name]');
    var toggles = form.querySelectorAll('[data-toggle]');

    var createTitle = dialog.getAttribute('data-create-title') || '新建';
    var editTitle = dialog.getAttribute('data-edit-title') || '编辑';
    var createSubmit = dialog.getAttribute('data-create-submit') || '保存';
    var editSubmit = dialog.getAttribute('data-edit-submit') || '保存';
    var createAction = dialog.getAttribute('data-create-action');
    var editAction = dialog.getAttribute('data-edit-action');

    function open(record) {
        var editing = record !== null;
        form.reset();
        Array.prototype.forEach.call(fields, function (field) {
            if (field.name === 'id') {
                field.value = editing ? record.id : '';
                return;
            }
            if (field.type === 'checkbox' || field.type === 'radio') {
                var picked = editing ? String(record[field.name] || '').split(',') : [];
                field.checked = picked.indexOf(field.value) >= 0;
                return;
            }
            if (!editing) {
                return;
            }
            var value = record[field.name];
            if (value !== undefined && value !== null) {
                field.value = value;
            }
        });
        heading.textContent = editing ? editTitle : createTitle;
        submit.textContent = editing ? editSubmit : createSubmit;
        if (createAction && editAction) {
            form.setAttribute('action', (editing ? editAction : createAction)
                .replace('{id}', editing ? record.id : ''));
        }
        dialog.showModal();
    }

    function readRecord(trigger) {
        var record = {};
        Array.prototype.forEach.call(fields, function (field) {
            if (field.type === 'checkbox' || field.type === 'radio') {
                return;
            }
            if (field.name === 'id') {
                record.id = trigger.getAttribute('data-id') || '';
                return;
            }
            var value = trigger.getAttribute('data-' + field.name.replace(/[A-Z]/g, function (c) {
                return '-' + c.toLowerCase();
            }));
            record[field.name] = value === null ? '' : value;
        });
        Array.prototype.forEach.call(toggles, function (toggle) {
            var group = toggle.getAttribute('data-toggle');
            if (record[group] !== undefined) {
                return;
            }
            record[group] = trigger.getAttribute('data-' + group.replace(/[A-Z]/g, function (c) {
                return '-' + c.toLowerCase();
            })) || '';
        });
        return record;
    }

    document.addEventListener('click', function (event) {
        var trigger = event.target.closest('[data-dialog-open]');
        if (trigger) {
            event.preventDefault();
            open(trigger.hasAttribute('data-id') ? readRecord(trigger) : null);
            return;
        }
        if (event.target.closest('[data-dialog-cancel]')) {
            event.preventDefault();
            dialog.close();
        }
    });

    // 点击遮罩关闭：dialog 自身即遮罩层，命中目标为 dialog 时说明点在内容区之外。
    dialog.addEventListener('click', function (event) {
        if (event.target === dialog) {
            dialog.close();
        }
    });
})();
