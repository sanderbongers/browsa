(() => {
    // The app's message object is missing where the WebView lacks WEB_MESSAGE_LISTENER.
    if (typeof tvBrowser === "undefined" || window.tvBrowserFrameReported) return;
    window.tvBrowserFrameReported = true;
    tvBrowser.postMessage((window === window.top ? "main " : "frame ") + location.href);
})();

// The focus model of SPEC 4.2. The app calls move and target in the main frame, so the page never sees the D-pad.
(() => {
    if (window !== window.top || window.tvBrowserFocus) return;
    const interactive = [
        "a[href]",
        "area[href]",
        "button",
        "input:not([type=hidden])",
        "select",
        "textarea",
        "summary",
        "iframe",
        "video[controls]",
        "[contenteditable]:not([contenteditable=false])",
        ...["button", "link", "tab", "menuitem", "checkbox", "radio", "switch", "option", "slider"].map(
            (r) => `[role=${r}]`,
        ),
        "[onclick]",
    ].join();
    const candidates = `${interactive},[tabindex]`;
    let current = null;
    let ring = null;

    // A panel that scrolls with nothing to focus inside takes the highlight itself, so the D-pad can scroll it.
    const emptyPanel = (el) =>
        el !== document.body &&
        el !== document.documentElement &&
        (el.scrollHeight > el.clientHeight + 1 || el.scrollWidth > el.clientWidth + 1) &&
        /auto|scroll|overlay/.test(getComputedStyle(el).overflow) &&
        !el.querySelector(candidates);

    const collect = (root, found = []) => {
        found.push(...root.querySelectorAll(candidates));
        for (const el of root.querySelectorAll("*")) if (el.shadowRoot) collect(el.shadowRoot, found);
        return found;
    };

    // Panels are looked for under a grid of points on the screen, as checking every element is slow on large pages.
    const panels = () => {
        const view = screenBox();
        const seen = new Set();
        const found = [];
        for (let i = 1; i < 6; i++) {
            for (let j = 1; j < 4; j++) {
                const x = view.left + ((view.right - view.left) * i) / 6;
                const y = view.top + ((view.bottom - view.top) * j) / 4;
                for (let n = hitAt(x, y); n && !seen.has(n); n = n.parentNode || n.host) {
                    seen.add(n);
                    if (n instanceof Element && emptyPanel(n)) found.push(n);
                }
            }
        }
        return found;
    };

    const contains = (el, node) => {
        for (let n = node; n; n = n.parentNode || n.host) if (n === el) return true;
        return false;
    };

    const hitAt = (x, y) => {
        let hit = document.elementFromPoint(x, y);
        while (hit?.shadowRoot) {
            const inner = hit.shadowRoot.elementFromPoint(x, y);
            if (!inner || inner === hit) break;
            hit = inner;
        }
        return hit;
    };

    // The screen in the page's coordinates. WebView 158 reports innerWidth and innerHeight in device pixels.
    const screenBox = () => {
        const v = visualViewport;
        return { left: v.offsetLeft, top: v.offsetTop, right: v.offsetLeft + v.width, bottom: v.offsetTop + v.height };
    };

    // The part on screen, with a point of it that is not covered by something else.
    const shownRect = (el, r = el.getBoundingClientRect()) => {
        const screen = screenBox();
        const box = {
            left: Math.max(r.left, screen.left),
            top: Math.max(r.top, screen.top),
            right: Math.min(r.right, screen.right),
            bottom: Math.min(r.bottom, screen.bottom),
        };
        const width = box.right - box.left;
        const height = box.bottom - box.top;
        if (width < 4 || height < 4) return null;
        for (const [fx, fy] of [
            [0.5, 0.5],
            [0.25, 0.25],
            [0.75, 0.25],
            [0.25, 0.75],
            [0.75, 0.75],
        ]) {
            const x = box.left + width * fx;
            const y = box.top + height * fy;
            if (contains(el, hitAt(x, y))) return { ...box, x, y };
        }
        return null;
    };

    // Shows nothing to look at, such as a helper button hidden in a corner.
    const blank = (el) => {
        if (el.matches("input, select, textarea, iframe, video, img") || el.children.length || el.textContent.trim()) {
            return false;
        }
        const style = getComputedStyle(el);
        const icon = (part) => !/^(none|normal)$/.test(getComputedStyle(el, part).content);
        return (
            !icon("::before") &&
            !icon("::after") &&
            style.maskImage === "none" &&
            style.backgroundImage === "none" &&
            /transparent|rgba\(.*, 0\)/.test(style.backgroundColor) &&
            !parseFloat(style.borderTopWidth) &&
            !parseFloat(style.borderBottomWidth)
        );
    };

    const usable = (el) =>
        !el.disabled &&
        !blank(el) &&
        !el.closest("[inert]") &&
        !(Number(el.getAttribute("tabindex")) < 0 && !el.matches(interactive));

    const visible = () => {
        const screen = visualViewport.width * visualViewport.height;
        const view = screenBox();
        pinnedCache.clear();
        // Position first, as it is the cheapest test and rules out most of a long page.
        return [...collect(document), ...panels()]
            .map((el) => ({ el, rect: el.getBoundingClientRect() }))
            .filter(
                ({ rect }) =>
                    rect.right > view.left &&
                    rect.left < view.right &&
                    rect.bottom > view.top &&
                    rect.top < view.bottom,
            )
            .filter(({ el }) => usable(el))
            .map(({ el, rect }) => {
                // Hit testing is the slowest check, so it runs only for the candidates a move looks at.
                let box;
                const shown = () => {
                    if (box === undefined) {
                        box = shownRect(el, rect);
                        const area = box && (box.right - box.left) * (box.bottom - box.top);
                        // A pinned element this large is a backdrop that closes a menu, not something to pick.
                        if (box && (area >= screen * 0.9 || (area > screen * 0.5 && pinned(el)))) box = null;
                    }
                    return box;
                };
                return { el, rect, shown };
            });
    };

    // Distance along the direction, and the gap and offset across it. Null when the box is not that way.
    const measure = (from, to, direction) => {
        const vertical = direction === "up" || direction === "down";
        const [near, far] = vertical ? ["top", "bottom"] : ["left", "right"];
        const [side1, side2] = vertical ? ["left", "right"] : ["top", "bottom"];
        const ahead = direction === "down" || direction === "right" ? to[near] - from[far] : from[near] - to[far];
        if (ahead < -4) return null;
        const gap = Math.max(0, to[side1] - from[side2], from[side1] - to[side2]);
        const offset = Math.abs(to[side1] + to[side2] - from[side1] - from[side2]) / 2;
        return Math.max(0, ahead) + 2 * gap + 0.2 * offset;
    };

    const startBox = (direction) => {
        const screen = screenBox();
        // Without a highlight on screen, Down starts from the top of the screen, Up from the bottom, and so on.
        const edge = { down: "top", up: "bottom", right: "left", left: "right" }[direction];
        return {
            ...screen,
            [direction === "up" || direction === "down" ? "top" : "left"]: screen[edge],
            [direction === "up" || direction === "down" ? "bottom" : "right"]: screen[edge],
        };
    };

    const scrollable = (el, direction) => {
        const vertical = direction === "up" || direction === "down";
        const root = el === document.scrollingElement;
        const axis = vertical ? "overflowY" : "overflowX";
        if (root) {
            // A page locks its scrolling this way while a dialog is open.
            const html = getComputedStyle(document.documentElement)[axis];
            const body = document.body ? getComputedStyle(document.body)[axis] : "visible";
            if (/hidden|clip/.test(html) || (html === "visible" && /hidden|clip/.test(body))) return false;
        } else if (!/auto|scroll|overlay/.test(getComputedStyle(el)[axis])) {
            return false;
        }
        if (direction === "down") return el.scrollTop + el.clientHeight < el.scrollHeight - 1;
        if (direction === "up") return el.scrollTop > 0;
        if (direction === "right") return el.scrollLeft + el.clientWidth < el.scrollWidth - 1;
        return el.scrollLeft > 0;
    };

    const scroller = (from, direction) => {
        for (let n = from; n; n = n.parentNode || n.host) {
            if (n instanceof Element && scrollable(n, direction)) return n;
        }
        return scrollable(document.scrollingElement, direction) ? document.scrollingElement : null;
    };

    const scroll = (el, direction) => {
        const root = el === document.scrollingElement;
        const step =
            0.8 *
            (direction === "up" || direction === "down"
                ? root
                    ? visualViewport.height
                    : el.clientHeight
                : root
                  ? visualViewport.width
                  : el.clientWidth);
        const sign = direction === "down" || direction === "right" ? 1 : -1;
        el.scrollBy({
            [direction === "up" || direction === "down" ? "top" : "left"]: sign * step,
            behavior: "instant",
        });
    };

    const draw = () => {
        if (current && !current.isConnected) current = null;
        if (!ring) {
            ring = document.createElement("tv-browser-focus");
            ring.attachShadow({ mode: "closed" });
        }
        // Modal dialogs, popovers and full screen draw above everything else, so the ring goes inside them.
        let layer = document.documentElement;
        for (let n = current; n; n = n.parentNode || n.host) {
            if (n instanceof Element && n.matches(":modal, :popover-open, :fullscreen")) {
                layer = n;
                break;
            }
        }
        if (ring.parentNode !== layer) layer.append(ring);
        const r = current && shownRect(current) && current.getBoundingClientRect();
        const style = {
            display: r ? "block" : "none",
            position: "fixed",
            "pointer-events": "none",
            "z-index": "2147483647",
            "box-sizing": "border-box",
            margin: "0",
            border: "3px solid #F2F3F5",
            "box-shadow": "0 0 0 2px rgba(0, 0, 0, 0.6), inset 0 0 0 2px rgba(0, 0, 0, 0.6)",
        };
        if (r) {
            Object.assign(style, {
                left: `${r.left - 3}px`,
                top: `${r.top - 3}px`,
                width: `${r.width + 6}px`,
                height: `${r.height + 6}px`,
                "border-radius": `calc(${getComputedStyle(current).borderTopLeftRadius} + 3px)`,
            });
        }
        for (const [name, value] of Object.entries(style)) ring.style.setProperty(name, value, "important");
    };

    let drawPending = false;
    const redraw = () => {
        if (drawPending || !current) return;
        drawPending = true;
        requestAnimationFrame(() => {
            drawPending = false;
            draw();
        });
    };
    addEventListener("scroll", redraw, { capture: true, passive: true });
    addEventListener("resize", redraw, { passive: true });
    setInterval(redraw, 300);

    const describe = (el) => {
        const text = (el.textContent || el.getAttribute("aria-label") || "").trim().replace(/\s+/g, " ");
        return `${el.tagName.toLowerCase()} "${text.slice(0, 30)}"`;
    };

    // Fixed and sticky elements stay on screen while the page scrolls under them.
    const pinnedCache = new Map();
    const pinned = (el) => {
        if (!(el instanceof Element)) return false;
        if (!pinnedCache.has(el)) {
            const parent = el.parentNode instanceof ShadowRoot ? el.parentNode.host : el.parentNode;
            pinnedCache.set(el, /fixed|sticky/.test(getComputedStyle(el).position) || pinned(parent));
        }
        return pinnedCache.get(el);
    };

    const nearest = (from, candidates, direction) =>
        candidates
            .filter(({ el }) => el !== current)
            .map((candidate) => ({ candidate, score: measure(from, candidate.rect, direction) }))
            .filter(({ score }) => score !== null)
            .sort((a, b) => a.score - b.score)
            .find(({ candidate }) => candidate.shown())?.candidate.el ?? null;

    const overlap = (a, b) => {
        const [r, q] = [a.getBoundingClientRect(), b.getBoundingClientRect()];
        return r.left < q.right && q.left < r.right && r.top < q.bottom && q.top < r.bottom;
    };

    const focus = (el) => {
        current = el;
        el.scrollIntoView({ block: "nearest", inline: "nearest" });
        draw();
        return `focused ${describe(el)}`;
    };

    // Up and Down prefer elements in the page's flow, then pinned ones (headers, bottom bars), then scrolling.
    const move = (direction) => {
        const onScreen = visible();
        // The highlighted element only has to show: the size limits are for choosing the next one.
        const own = current && onScreen.find(({ el, rect }) => el === current && shownRect(el, rect));
        const vertical = direction === "up" || direction === "down";
        // While a fixed dialog or menu covers the page, its own elements are all there is.
        const flow = onScreen.filter(({ el }) => !pinned(el));
        const preferFlow = vertical && flow.some(({ shown }) => shown());
        // Leaving a bar for the flow starts from its near edge, so an element partly under the bar is still ahead.
        const onBar = own && preferFlow && pinned(current);
        const { left, top, right, bottom } = own ? own.rect : {};
        const edge =
            onBar && (direction === "down" ? { left, right, top, bottom: top } : { left, right, top: bottom, bottom });
        const from = edge || (own ? own.rect : startBox(direction));
        // Inside a panel that scrolls that way, the panel scrolls before the highlight leaves it.
        const panel = own && scroller(current, direction);
        const inPanel = panel && panel !== document.scrollingElement;
        const allowed = (el) => el && !(inPanel && !contains(panel, el));
        const best = nearest(from, preferFlow ? flow : onScreen, direction);
        const bars = onScreen.filter(({ el }) => pinned(el));
        // Other bars are measured from the bar itself, so its neighbours in the same row are not ahead.
        const pinnedBest = preferFlow && nearest(own ? own.rect : from, bars, direction);
        // The next element in the flow lying partly under a bar makes the bar the next thing on screen.
        if (allowed(pinnedBest) && (!best || overlap(best, pinnedBest))) return focus(pinnedBest);
        if (allowed(best)) return focus(best);
        const view = screenBox();
        const target =
            panel || scroller(current || hitAt((view.left + view.right) / 2, (view.top + view.bottom) / 2), direction);
        if (!target) return "nothing that way";
        scroll(target, direction);
        if (target === document.scrollingElement && current && pinned(current)) {
            // Leaving a bar as the page scrolls: the highlight moves into the flow at the far side of the screen.
            current = null;
            const next = nearest(
                startBox(direction),
                visible().filter(({ el }) => !pinned(el)),
                direction,
            );
            if (next) return focus(next);
            draw();
        }
        return `scrolled ${target === document.scrollingElement ? "page" : describe(target)}`;
    };

    // A visible point of the highlighted element, as fractions of the screen's width and height.
    const target = () => {
        const box = current?.isConnected && shownRect(current);
        if (!box) return null;
        const v = visualViewport;
        return [(box.x - v.offsetLeft) / v.width, (box.y - v.offsetTop) / v.height];
    };

    Object.defineProperty(window, "tvBrowserFocus", { value: Object.freeze({ move, target }) });
})();
