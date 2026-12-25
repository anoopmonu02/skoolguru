/*
 * Shared on-screen masking for mobile numbers (Dec 2026).
 * Mobile numbers: first 2 + last 2 digits visible on screen, eye icon reveals, exports carry the
 * full number. (Aadhaar, APAAR, account number and email are masked by the SERVER for users
 * without "View Sensitive Student Data" - see SensitiveDataMasker - so they need nothing here.)
 *
 *   SgMask.mobileHtml(raw)        -> masked span + eye button (raw is escaped here)
 *   SgMask.exportBody(data, row, column, node)
 *                                 -> DataTables exportOptions.format.body: full value for
 *                                    masked cells, plain text for the rest
 * Vanilla JS: works on pages with or without jQuery.
 */
(function () {
    function esc(v) {
        return String(v == null ? '' : v).replace(/[&<>"']/g, function (c) {
            return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
        });
    }
    function maskMobile(raw) {
        var v = String(raw || '');
        if (v.length <= 4) return v;
        return v.slice(0, 2) + 'x'.repeat(v.length - 4) + v.slice(-2);
    }
    function mobileHtml(raw) {
        if (!raw) return '';
        var full = esc(raw), masked = esc(maskMobile(raw));
        return '<span class="mask-cell sg-mask-cell"><span class="mask-text sg-mask-text" data-full="' + full +
            '" data-masked="' + masked + '" data-revealed="false">' + masked + '</span>' +
            '<button type="button" class="mask-toggle sg-mask-toggle" title="Show"><i class="bi bi-eye"></i></button></span>';
    }
    function exportBody(data, row, column, node) {
        var t = node && node.querySelector ? node.querySelector('.sg-mask-text, .mask-text') : null;
        if (t) return t.getAttribute('data-full') || '';
        var d = document.createElement('div');
        d.innerHTML = String(data == null ? '' : data);
        return (d.textContent || '').trim();
    }
    document.addEventListener('click', function (e) {
        var btn = e.target.closest ? e.target.closest('.sg-mask-toggle') : null;
        if (!btn) return;
        e.preventDefault();
        e.stopPropagation(); // e.g. Fee Cancel: the contact number is itself a clickable button
        var t = btn.parentNode.querySelector('.sg-mask-text');
        if (!t) return;
        var show = t.getAttribute('data-revealed') !== 'true';
        t.textContent = show ? t.getAttribute('data-full') : t.getAttribute('data-masked');
        t.setAttribute('data-revealed', show ? 'true' : 'false');
        btn.title = show ? 'Hide' : 'Show';
        var i = btn.querySelector('i');
        if (i) i.className = show ? 'bi bi-eye-slash' : 'bi bi-eye';
    }, true);
    window.SgMask = { maskMobile: maskMobile, mobileHtml: mobileHtml, exportBody: exportBody };
})();
