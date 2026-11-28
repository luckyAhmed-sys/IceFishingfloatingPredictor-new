import { WebPlugin } from '@capacitor/core';
import type { IceFishingAutoDetectionPlugin } from './definitions';
export declare class IceFishingAutoDetectionWeb extends WebPlugin implements IceFishingAutoDetectionPlugin {
    echo(options: {
        value: string;
    }): Promise<{
        value: string;
    }>;
    requestScreenCapture(): Promise<{
        success: boolean;
        message: string;
    }>;
    stopScreenCapture(): Promise<{
        success: boolean;
        message: string;
    }>;
}
