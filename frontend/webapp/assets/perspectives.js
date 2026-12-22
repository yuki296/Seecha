// Keep the participant present while they write a private note instead of viewing chat.
const presenceTimer = setInterval(async () => {
    try {
        const response = await fetch(location.href, {
            method: "HEAD",
            cache: "no-store",
            signal: AbortSignal.timeout(5000)
        });
        if (response.status === 401 || response.status === 404 || response.redirected) {
            clearInterval(presenceTimer);
        }
    } catch {
        // A temporary connection failure can recover on the next check.
    }
}, 30000);
