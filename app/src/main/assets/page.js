(() => {
    // Runs once per document, even where the app injects it again at page start.
    if (window.tvBrowserInstalled) return;
    window.tvBrowserInstalled = true;

    // Pauses this document's media, then asks its frames to do the same, as other origins' frames are out of reach.
    const pauseMedia = () => {
        document.querySelectorAll("video, audio").forEach((media) => media.pause());
        for (let i = 0; i < window.frames.length; i++) window.frames[i].postMessage({ tvBrowserPause: true }, "*");
    };
    window.addEventListener("message", (event) => {
        if (event.data && event.data.tvBrowserPause) pauseMedia();
    });
    window.tvBrowserPauseMedia = pauseMedia;

    // The app's message object is missing where the WebView lacks WEB_MESSAGE_LISTENER.
    if (typeof tvBrowser !== "undefined") {
        tvBrowser.postMessage((window === window.top ? "main " : "frame ") + location.href);
    }
})();
