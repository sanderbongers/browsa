(() => {
    // Runs once per document, even where the app injects it again at page start.
    if (window.browsaInstalled) return;
    window.browsaInstalled = true;

    // Pauses this document's media, then asks its frames to do the same, as other origins' frames are out of reach.
    const pauseMedia = () => {
        document.querySelectorAll("video, audio").forEach((media) => media.pause());
        for (let i = 0; i < window.frames.length; i++) window.frames[i].postMessage({ browsaPause: true }, "*");
    };

    // Plays or pauses the video that fills the screen, passing it on when that is in a frame.
    const toggleVideo = () => {
        let shown = document.fullscreenElement;
        while (shown && shown.shadowRoot && shown.shadowRoot.fullscreenElement) {
            shown = shown.shadowRoot.fullscreenElement;
        }
        if (!shown) return;
        // Into shadow roots too, where players built as web components keep their video.
        const videosIn = (root) =>
            [...root.querySelectorAll("*")].flatMap((element) => [
                ...(element.matches("video, iframe") ? [element] : []),
                ...(element.shadowRoot ? videosIn(element.shadowRoot) : []),
            ]);
        const videos = shown.matches("video, iframe")
            ? [shown]
            : [...videosIn(shown), ...(shown.shadowRoot ? videosIn(shown.shadowRoot) : [])];
        const area = (element) => {
            const box = element.getBoundingClientRect();
            return box.width * box.height;
        };
        // The largest, because a player can hold previews and advertisements too.
        const largest = videos.sort((a, b) => area(b) - area(a))[0];
        if (!largest) return;
        if (largest.tagName === "IFRAME") {
            largest.contentWindow.postMessage({ browsaToggle: true }, "*");
        } else if (largest.paused) {
            largest.play().catch(() => {});
        } else {
            largest.pause();
        }
    };
    window.addEventListener("message", (event) => {
        if (!event.data) return;
        if (event.data.browsaPause) pauseMedia();
        // Only from the page around this frame, so what is embedded cannot work the video.
        if (event.data.browsaToggle && window !== window.parent && event.source === window.parent) toggleVideo();
    });
    window.browsaPauseMedia = pauseMedia;
    window.browsaToggleVideo = toggleVideo;
})();
