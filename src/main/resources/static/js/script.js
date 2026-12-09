/*const sidebarToggle = document.querySelector("#sidebar-toggle");
sidebarToggle.addEventListener("click",function(){
    document.querySelector("#sidebar").classList.toggle("collapsed");
});

document.querySelector(".theme-toggle").addEventListener("click",() => {
    toggleLocalStorage();
    toggleRootClass();
});

function toggleRootClass(){
    const current = document.documentElement.getAttribute('data-bs-theme');
    const inverted = current == 'dark' ? 'light' : 'dark';
    document.documentElement.setAttribute('data-bs-theme',inverted);
}

function toggleLocalStorage(){
    if(isLight()){
        localStorage.removeItem("light");
    }else{
        localStorage.setItem("light","set");
    }
}

function isLight(){
    return localStorage.getItem("light");
}

if(isLight()){
    toggleRootClass();
}*/
/*
const hamBurger = document.querySelector(".toggle-btn");

hamBurger.addEventListener("click", function () {
    document.querySelector("#sidebar").classList.toggle("expand");
});*/

// ─── Sidebar Toggle (hamburger) ───────────────────────────────────────────────
/*
const hamBurger = document.querySelector(".toggle-btn");

hamBurger.addEventListener("click", function () {
    const sidebar = document.querySelector("#sidebar");
    sidebar.classList.toggle("expand");

    // Persist sidebar open/closed state
    if (sidebar.classList.contains("expand")) {
        localStorage.setItem("sidebarExpanded", "true");
    } else {
        localStorage.removeItem("sidebarExpanded");
    }
});

// ─── Restore sidebar expand state on page load ────────────────────────────────
if (localStorage.getItem("sidebarExpanded") === "true") {
    document.querySelector("#sidebar").classList.add("expand");
}

// ─── Persist active submenu (dropdown) across page reloads ───────────────────
// When any Bootstrap collapse inside the sidebar is shown, save its id.
// When it's hidden, remove it from storage.
const sidebarDropdowns = document.querySelectorAll("#sidebar .sidebar-dropdown");

sidebarDropdowns.forEach(function (dropdown) {
    // Restore open state before Bootstrap initialises so there's no flicker
    if (localStorage.getItem("activeSubmenu") === dropdown.id) {
        dropdown.classList.add("show");

        // Also update the toggle link so the caret / arrow renders correctly
        const toggleLink = document.querySelector(
            '[data-bs-target="#' + dropdown.id + '"]'
        );
        if (toggleLink) {
            toggleLink.setAttribute("aria-expanded", "true");
            toggleLink.classList.remove("collapsed");
        }
    }

    // Listen for Bootstrap collapse events
    dropdown.addEventListener("show.bs.collapse", function () {
        localStorage.setItem("activeSubmenu", this.id);
    });

    dropdown.addEventListener("hide.bs.collapse", function () {
        // Only remove if this is the one that was stored
        if (localStorage.getItem("activeSubmenu") === this.id) {
            localStorage.removeItem("activeSubmenu");
        }
    });
});*/



/* =============================================================
   script.js  —  Avadh-Shiksha Portal
   Works with the new base.html sidebar (id="sidebar",
   toggle button id="sidebarToggle", collapsed class = "collapsed")
   ============================================================= */

/* =============================================================
   script.js  —  Avadh-Shiksha Portal
   Works with the new base.html sidebar (id="sidebar",
   toggle button id="sidebarToggle", collapsed class = "collapsed")
   ============================================================= */
$(document).ajaxError(function(event, xhr) {
    if (xhr.status === 403) {
        toastr.error('You do not have permission to perform this action.');
    } else if (xhr.status === 401) {
        window.location.href = '/sms/login';
    }
});
(function () {
    'use strict';

    /* ----------------------------------------------------------
       1. ELEMENT REFS
    ---------------------------------------------------------- */
    const sidebar    = document.getElementById('sidebar');
    const toggleBtn  = document.getElementById('sidebarToggle');
    const overlay    = document.getElementById('sidebarOverlay');

    if (!sidebar || !toggleBtn) return; // guard — exits if base layout not present

    /* ----------------------------------------------------------
       2. HELPERS
    ---------------------------------------------------------- */
    function isMobile() {
        return window.innerWidth <= 768;
    }

    /* ----------------------------------------------------------
       3. SIDEBAR OPEN / CLOSE
    ---------------------------------------------------------- */
    function setSidebarState(collapsed) {
        if (isMobile()) {
            // Mobile: slide drawer in/out
            sidebar.classList.toggle('mobile-open', !collapsed);
            if (overlay) overlay.classList.toggle('active', !collapsed);
        } else {
            // Desktop: shrink to icon rail
            sidebar.classList.toggle('collapsed', collapsed);
            try {
                localStorage.setItem('sidebarCollapsed', String(collapsed));
            } catch (e) { /* storage blocked */ }
        }
    }

    // Restore desktop state on page load
    if (!isMobile()) {
        try {
            if (localStorage.getItem('sidebarCollapsed') === 'true') {
                sidebar.classList.add('collapsed');
            }
        } catch (e) { /* storage blocked */ }
    }

    // Hamburger click
    toggleBtn.addEventListener('click', function () {
        if (isMobile()) {
            const isOpen = sidebar.classList.contains('mobile-open');
            setSidebarState(isOpen);          // if open → close, vice-versa
        } else {
            const isCollapsed = sidebar.classList.contains('collapsed');
            setSidebarState(!isCollapsed);    // toggle
        }
    });

    // Close on overlay tap (mobile)
    if (overlay) {
        overlay.addEventListener('click', function () {
            setSidebarState(true);
        });
    }

    /* ----------------------------------------------------------
       4. PERSIST ACTIVE SUBMENU ACROSS PAGE RELOADS
    ---------------------------------------------------------- */
    const dropdowns = document.querySelectorAll('#sidebar .sidebar-dropdown');

    dropdowns.forEach(function (dropdown) {
        if (!dropdown.id) return;

        // Restore open state synchronously before Bootstrap boots
        // (prevents collapse flicker)
        try {
            if (localStorage.getItem('activeSubmenu') === dropdown.id) {
                dropdown.classList.add('show');
                const trigger = document.querySelector(
                    '[data-bs-target="#' + dropdown.id + '"]'
                );
                if (trigger) {
                    trigger.setAttribute('aria-expanded', 'true');
                    trigger.classList.remove('collapsed');
                }
            }
        } catch (e) { /* storage blocked */ }

        // Save on open
        dropdown.addEventListener('show.bs.collapse', function () {
            try { localStorage.setItem('activeSubmenu', this.id); } catch (e) {}
        });

        // Remove on close
        dropdown.addEventListener('hide.bs.collapse', function () {
            try {
                if (localStorage.getItem('activeSubmenu') === this.id) {
                    localStorage.removeItem('activeSubmenu');
                }
            } catch (e) {}
        });
    });

    /* ----------------------------------------------------------
       5. MARK ACTIVE LINK based on current URL
    ---------------------------------------------------------- */
    (function markActiveLink() {
        const path = window.location.pathname;
        let bestMatch = null;
        let bestLength = 0;

        document.querySelectorAll('.sidebar-link').forEach(function (link) {
            const href = link.getAttribute('href');
            if (!href || href === '#') return;

            // Strip Thymeleaf context path artifacts if present
            const cleanHref = href.split('?')[0];

            if (path === cleanHref || path.startsWith(cleanHref + '/')) {
                // Longest-match wins (most specific link)
                if (cleanHref.length > bestLength) {
                    bestLength = cleanHref.length;
                    bestMatch = link;
                }
            }
        });

        if (bestMatch) {
            bestMatch.classList.add('active');

            // Expand every ancestor .sidebar-dropdown
            let parent = bestMatch.closest('.sidebar-dropdown');
            while (parent) {
                parent.classList.add('show');
                const trigger = document.querySelector(
                    '[data-bs-target="#' + parent.id + '"]'
                );
                if (trigger) {
                    trigger.setAttribute('aria-expanded', 'true');
                    trigger.classList.remove('collapsed');
                }
                // Walk up another level (nested Reports → sub-group)
                const grandParent = parent.parentElement
                    ? parent.parentElement.closest('.sidebar-dropdown')
                    : null;
                parent = grandParent;
            }
        }
    })();

    /* ----------------------------------------------------------
       6. FEE AMOUNT VISIBILITY TOGGLE
       (Used on dashboard / fee pages)
    ---------------------------------------------------------- */
    document.addEventListener('change', function (e) {
        if (!e.target.classList.contains('toggle-fee-amount')) return;
        const card      = e.target.closest('.card-body');
        if (!card) return;
        const amountEl  = card.querySelector('.fee-amount');
        if (!amountEl) return;
        const actual    = amountEl.dataset.actual || '';
        amountEl.textContent = e.target.checked ? actual : '******';
    });

})();

/* ============================================================================
   showMsg — canonical toast helper.

   This exact function was copy-pasted into 73 templates (with three slightly
   different parameter names but identical bodies). Defining it once here means
   templates can just call showMsg(...) - script.js is loaded last by base.html,
   so it is always available by the time any event handler or AJAX callback runs.

   Kept the original signature and toastr options byte-for-byte so behaviour,
   timing and positioning are unchanged.
   ============================================================================ */
function showMsg(msgType, msg, headerValue) {
    if (typeof toastr === "undefined") { console.warn("toastr not loaded:", msg); return; }
    toastr.options = {
        "closeButton": true,
        "debug": false,
        "newestOnTop": false,
        "progressBar": false,
        "positionClass": "toast-top-right",
        "preventDuplicates": false,
        "onclick": null,
        "showDuration": "600",
        "hideDuration": "1000",
        "timeOut": "5000",
        "extendedTimeOut": "1000",
        "showEasing": "swing",
        "hideEasing": "linear",
        "showMethod": "fadeIn",
        "hideMethod": "fadeOut"
    };
    toastr[msgType](msg, headerValue);
}

/* ============================================================================
   formatINR — Indian-grouped currency for client-side rendering.

   Most fee reports build their tables in JavaScript from AJAX responses, so the
   server-side MoneyFormatter bean never sees those numbers. They were being
   printed raw ("125000.00", or worse "125000" with ".00" glued on by hand).

   toLocaleString('en-IN', ...) gives the correct Indian grouping: 1,25,000.00
   ============================================================================ */
function formatINR(value) {
    var n = parseFloat(value);
    if (isNaN(n)) { return value == null ? "" : value; }
    return n.toLocaleString("en-IN", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

/* ============================================================================
   Theme toggle — light <-> dark, persisted in localStorage.
   The initial value is applied by an inline script in base.html BEFORE paint;
   this only handles clicks and keeps the icon in sync.
   ============================================================================ */
(function () {
    function iconFor(theme) { return theme === "dark" ? "bi-sun" : "bi-moon-stars"; }
    document.addEventListener("DOMContentLoaded", function () {
        var btn = document.getElementById("themeToggle");
        if (!btn) return;
        var icon = btn.querySelector("i");
        function sync() {
            var t = document.documentElement.getAttribute("data-bs-theme") === "dark" ? "dark" : "light";
            if (icon) icon.className = "bi " + iconFor(t);
        }
        sync();
        btn.addEventListener("click", function () {
            var dark = document.documentElement.getAttribute("data-bs-theme") === "dark";
            if (dark) { document.documentElement.removeAttribute("data-bs-theme"); localStorage.setItem("theme", "light"); }
            else      { document.documentElement.setAttribute("data-bs-theme", "dark"); localStorage.setItem("theme", "dark"); }
            sync();
        });
    });
})();


/* ============================================================================
   Sidebar Menu Search
   Live-filters top-level items and dropdown children by typed text.
   - If a top-level item's own label matches, show it and all its children.
   - If any dropdown child matches, show the parent and only the matching
     children, and auto-expand the dropdown.
   - Section labels hide when they have no visible items under them until the
     next section label.
   - Esc or clear button restores the full menu and collapses what we opened.
   ========================================================================== */
(function () {
    "use strict";
    document.addEventListener("DOMContentLoaded", function () {
        const input    = document.getElementById("sidebarSearch");
        const clearBtn = document.getElementById("sidebarSearchClear");
        const nav      = document.querySelector(".sidebar-nav");
        const navWrap  = document.querySelector(".sidebar-nav-wrap");
        if (!input || !nav) return;

        // "No results" row — appended once to the nav scroll area
        let emptyRow = null;
        if (navWrap) {
            emptyRow = document.createElement("div");
            emptyRow.className = "sidebar-search-empty";
            emptyRow.textContent = "No menu items match.";
            navWrap.appendChild(emptyRow);
        }

        // Track dropdowns we auto-opened so we can close them on clear
        const autoOpened = new Set();

        function openCollapse(el) {
            if (!el || !window.bootstrap) return;
            const inst = bootstrap.Collapse.getInstance(el) || new bootstrap.Collapse(el, { toggle: false });
            if (!el.classList.contains("show")) inst.show();
        }
        function closeCollapse(el) {
            if (!el || !window.bootstrap) return;
            const inst = bootstrap.Collapse.getInstance(el) || new bootstrap.Collapse(el, { toggle: false });
            if (el.classList.contains("show")) inst.hide();
        }

        function clearFilter() {
            nav.querySelectorAll(".sb-hide").forEach(el => el.classList.remove("sb-hide"));
            autoOpened.forEach(id => closeCollapse(document.getElementById(id)));
            autoOpened.clear();
            if (emptyRow) emptyRow.classList.remove("show");
            if (clearBtn) clearBtn.hidden = true;
        }

        function applySidebarSearch(q) {
            q = (q || "").trim().toLowerCase();
            if (!q) { clearFilter(); return; }
            if (clearBtn) clearBtn.hidden = false;

            let anyTop = false;
            const topChildren = Array.from(nav.children);

            topChildren.forEach(li => {
                if (!li.classList.contains("sidebar-item")) return;

                const topLink = li.querySelector(":scope > .sidebar-link");
                const topSpan = topLink ? topLink.querySelector("span") : null;
                const topText = topSpan ? topSpan.textContent.toLowerCase() : "";
                const dropdown = li.querySelector(":scope > .sidebar-dropdown");

                if (dropdown) {
                    const parentMatches = topText.includes(q);
                    let anyChild = false;

                    dropdown.querySelectorAll(":scope > li.sidebar-item").forEach(childLi => {
                        if (childLi.querySelector("hr")) { childLi.classList.add("sb-hide"); return; }
                        const childSpan = childLi.querySelector(".sidebar-link span");
                        const childText = childSpan ? childSpan.textContent.toLowerCase() : "";
                        const match = parentMatches || childText.includes(q);
                        childLi.classList.toggle("sb-hide", !match);
                        if (match) anyChild = true;
                    });

                    if (parentMatches || anyChild) {
                        li.classList.remove("sb-hide");
                        if (dropdown.id) {
                            if (!dropdown.classList.contains("show")) autoOpened.add(dropdown.id);
                            openCollapse(dropdown);
                        }
                        anyTop = true;
                    } else {
                        li.classList.add("sb-hide");
                    }
                } else {
                    const match = topText.includes(q);
                    li.classList.toggle("sb-hide", !match);
                    if (match) anyTop = true;
                }
            });

            // Hide section labels whose range has no visible items
            topChildren.forEach((el, idx) => {
                if (!el.classList.contains("nav-section-label")) return;
                let visible = false;
                for (let i = idx + 1; i < topChildren.length; i++) {
                    const n = topChildren[i];
                    if (n.classList.contains("nav-section-label")) break;
                    if (n.classList.contains("sidebar-item") && !n.classList.contains("sb-hide")) { visible = true; break; }
                }
                el.classList.toggle("sb-hide", !visible);
            });

            if (emptyRow) emptyRow.classList.toggle("show", !anyTop);
        }

        input.addEventListener("input", () => applySidebarSearch(input.value));
        input.addEventListener("keydown", (e) => {
            if (e.key === "Escape") { input.value = ""; clearFilter(); input.blur(); }
        });
        if (clearBtn) {
            clearBtn.addEventListener("click", () => {
                input.value = "";
                clearFilter();
                input.focus();
            });
        }

        // Ctrl/Cmd+K focuses the menu search
        document.addEventListener("keydown", (e) => {
            if ((e.metaKey || e.ctrlKey) && (e.key === "k" || e.key === "K")) {
                e.preventDefault();
                input.focus();
                input.select();
            }
        });
    });
})();
