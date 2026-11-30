import { IceFishingAutoDetection } from 'ice-fishing-auto-detection';

let registered = false;

window.startIceFishingDetection = async () => {
    try {
        if (!registered) {
            await IceFishingAutoDetection.addListener('screenChange', event => {
                window.dispatchEvent(new CustomEvent('iceFishingScreenChange', { detail: event }));
            });
            await IceFishingAutoDetection.addListener('detectionResult', result => {
                window.dispatchEvent(new CustomEvent('iceFishingDetectionResult', { detail: result }));
            });
            registered = true;
        }
        return await IceFishingAutoDetection.requestScreenCapture();
    } catch (error) {
        console.error('Start detection failed:', error);
        throw error;
    }
};

window.stopIceFishingDetection = async () => {
    try {
        return await IceFishingAutoDetection.stopScreenCapture();
    } catch (error) {
        console.error('Stop detection failed:', error);
        throw error;
    }
};
