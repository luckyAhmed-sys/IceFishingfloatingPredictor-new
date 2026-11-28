var capacitorIceFishingAutoDetection = (function (exports, core) {
    'use strict';

    const IceFishingAutoDetection = core.registerPlugin('IceFishingAutoDetection', {
        web: () => Promise.resolve().then(function () { return web; }).then((m) => new m.IceFishingAutoDetectionWeb()),
    });

    class IceFishingAutoDetectionWeb extends core.WebPlugin {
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

    var web = /*#__PURE__*/Object.freeze({
        __proto__: null,
        IceFishingAutoDetectionWeb: IceFishingAutoDetectionWeb
    });

    exports.IceFishingAutoDetection = IceFishingAutoDetection;

    return exports;

})({}, capacitorExports);
//# sourceMappingURL=plugin.js.map
