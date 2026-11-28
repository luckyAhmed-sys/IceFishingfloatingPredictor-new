import { WebPlugin } from '@capacitor/core';
export class IceFishingAutoDetectionWeb extends WebPlugin {
    async echo(options) {
        console.log('ECHO', options);
        return options;
    }
    async requestScreenCapture() {
        return {
            success: false,
            message: 'Screen capture is only available on Android.'
        };
    }
    async stopScreenCapture() {
        return {
            success: false,
            message: 'Screen capture is only available on Android.'
        };
    }
}
//# sourceMappingURL=web.js.map