import brightness from '@system.brightness';
import vibrator from '@system.vibrator';
import { P2pClient } from '../../common/wearengine';
import { PHONE_PACKAGE_NAME, PHONE_SHA256_FINGERPRINT } from '../../common/constant';

const DEMO_STEPS = [
    { arrow: '↑', dist: '500 m', street: 'Đi thẳng Đ. Lê Lợi', eta: '10 phút • 3.1 km', vib: true },
    { arrow: '↱', dist: '150 m', street: 'Rẽ phải Đ. Nguyễn Huệ', eta: '8 phút • 2.4 km', vib: true },
    { arrow: '⟳', dist: '200 m', street: 'Vòng xuyến lối ra 2', eta: '5 phút • 1.2 km', vib: true },
    { arrow: '🏁', dist: '30 m', street: 'Điểm đến bên phải', eta: '1 phút', vib: true }
];

export default {
    data: {
        statusText: 'Chờ kết nối ĐT...',
        arrow: '🧭',
        distance: 'Sẵn sàng',
        street: 'Mở Google Maps trên điện thoại',
        eta: 'NavWatch Personal',
        keepOn: true,
        demoIndex: 0,
        p2pClient: null
    },

    onInit() {
        this.applyKeepScreenOn(true);
        this.initWearEngine();
    },

    onShow() {
        this.applyKeepScreenOn(this.keepOn);
    },

    onDestroy() {
        this.applyKeepScreenOn(false);
        if (this.p2pClient) {
            this.p2pClient.unregisterReceiver({
                onSuccess() {},
                onFailure() {}
            });
        }
    },

    initWearEngine() {
        try {
            this.p2pClient = new P2pClient();
            this.p2pClient.setPeerPkgName(PHONE_PACKAGE_NAME);
            this.p2pClient.setPeerFingerPrint(PHONE_SHA256_FINGERPRINT);

            const self = this;
            this.p2pClient.registerReceiver({
                onSuccess() {
                    self.statusText = 'Đã kết nối ĐT';
                },
                onFailure(code, msg) {
                    self.statusText = 'Chế độ chờ (' + code + ')';
                    console.error('WearEngine receiver error: ' + msg);
                },
                onReceiveMessage(data) {
                    if (data && data.isFileType) return;
                    self.handleIncomingPayload(data);
                }
            });
        } catch (e) {
            this.statusText = 'Lỗi WearEngine';
        }
    },

    handleIncomingPayload(raw) {
        try {
            const payload = typeof raw === 'string' ? JSON.parse(raw) : JSON.parse(String(raw));
            if (payload.active === false) {
                this.statusText = 'Đã kết thúc';
                this.arrow = '🏁';
                this.distance = 'Hoàn thành';
                this.street = 'Đã dừng dẫn đường';
                this.eta = '';
                return;
            }
            this.statusText = 'Đang dẫn đường';
            this.arrow = payload.arrow || '🧭';
            this.distance = payload.dist || payload.label || 'Chỉ đường';
            this.street = payload.street || '';
            this.eta = payload.eta ? ('⏱ ' + payload.eta) : '';

            if (payload.vib) {
                this.triggerVibration();
            }
        } catch (e) {
            this.street = String(raw);
        }
    },

    toggleKeepScreenOn() {
        this.keepOn = !this.keepOn;
        this.applyKeepScreenOn(this.keepOn);
    },

    applyKeepScreenOn(enabled) {
        brightness.setKeepScreenOn({
            keepScreenOn: enabled,
            success() {},
            fail(data, code) {
                console.error('KeepScreenOn error: ' + code);
            }
        });
    },

    triggerVibration() {
        vibrator.vibrate({
            mode: 'short',
            success() {},
            fail() {}
        });
    },

    runDemoStep() {
        const step = DEMO_STEPS[this.demoIndex % DEMO_STEPS.length];
        this.demoIndex += 1;
        this.statusText = 'Chế độ Demo';
        this.arrow = step.arrow;
        this.distance = step.dist;
        this.street = step.street;
        this.eta = '⏱ ' + step.eta;
        this.triggerVibration();
    }
};
