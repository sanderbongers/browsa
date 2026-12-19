(() => {
    // Runs once per document, even where the app injects it again at page start.
    if (window.browsaInstalled) return;
    window.browsaInstalled = true;

    // Pauses this document's media, then asks its frames to do the same, as other origins' frames are out of reach.
    const pauseMedia = () => {
        document.querySelectorAll("video, audio").forEach((media) => media.pause());
        for (let i = 0; i < window.frames.length; i++) window.frames[i].postMessage({ browsaPause: true }, "*");
    };
    window.addEventListener("message", (event) => {
        if (event.data && event.data.browsaPause) pauseMedia();
    });
    window.browsaPauseMedia = pauseMedia;

    // The app's message object is missing where the WebView lacks WEB_MESSAGE_LISTENER.
    if (typeof browsa !== "undefined") {
        browsa.postMessage((window === window.top ? "main " : "frame ") + location.href);
    }
})();
