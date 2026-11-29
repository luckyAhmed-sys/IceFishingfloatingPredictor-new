import { IceFishingAutoDetection } from 'ice-fishing-auto-detection';

let listenersRegistered = false;

window.startIceFishingDetection = async function () {
    try {
        if (!listenersRegistered) {
            await IceFishingAutoDetection.addListener(
                'screenChange',
                (event) => {
                    window.dispatchEvent(
                        new CustomEvent('iceFishingScreenChange', {
                            detail: event
                        })
                    );
                }
            );

            await IceFishingAutoDetection.addListener(
                'detectionResult',
                (result) => {
                    window.dispatchEvent(
                        new CustomEvent('iceFishingDetectionResult', {
                            detail: result
                        })
                    );
                }
            );

            listenersRegistered = true;
        }

        return await IceFishingAutoDetection.requestScreenCapture();

    } catch (error) {
        console.error('Ice Fishing detection error:', error);
        throw error;
    }
};

window.stopIceFishingDetection = async function () {
    try {
        return await IceFishingAutoDetection.stopScreenCapture();
    } catch (error) {
        console.error('Stop detection error:', error);
        throw error;
    }
};
