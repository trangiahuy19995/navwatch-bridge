/**
 * HƯỚNG DẪN QUAN TRỌNG:
 * Hãy tải gói "Wear Engine SDK (Lite Wearable JS)" từ Huawei Developer Portal
 * (developer.huawei.com) và chép đè file `wearengine.js` chính thức vào đúng đường dẫn này:
 * watch-app/entry/src/main/js/MainAbility/common/wearengine.js
 *
 * Stub mặc định dưới đây chỉ giúp project biên dịch được trước khi chép SDK thật
 * và thông báo trạng thái trên màn hình đồng hồ.
 */
export class P2pClient {
    setPeerPkgName(pkg) {
        this.pkg = pkg;
    }

    setPeerFingerPrint(fp) {
        this.fp = fp;
    }

    registerReceiver(receiver) {
        if (receiver && typeof receiver.onFailure === "function") {
            receiver.onFailure(-1, "Chưa chép wearengine.js từ Huawei SDK");
        }
    }

    unregisterReceiver(cb) {
        if (cb && typeof cb.onSuccess === "function") {
            cb.onSuccess();
        }
    }
}
