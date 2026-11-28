import { registerPlugin } from '@capacitor/core';
const IceFishingAutoDetection = registerPlugin('IceFishingAutoDetection', {
    web: () => import('./web').then((m) => new m.IceFishingAutoDetectionWeb()),
});
export * from './definitions';
export { IceFishingAutoDetection };
//# sourceMappingURL=index.js.map