(() => {
    // The app's message object is missing where the WebView lacks WEB_MESSAGE_LISTENER.
    if (typeof tvBrowser === "undefined" || window.tvBrowserFrameReported) return;
    window.tvBrowserFrameReported = true;
    tvBrowser.postMessage((window === window.top ? "main " : "frame ") + location.href);
})();
