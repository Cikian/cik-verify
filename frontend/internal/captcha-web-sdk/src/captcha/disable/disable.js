const TYPE = "DISABLE";
import "./disable.scss"
import {Dom} from "../common/common";

function getTemplate(styleConfig) {
   return `
    <div id="captcha" class="captcha-disable">
        <div class="content">
           <div class="bg-img-div"></div>
        </div>
    </div>
    `;
}
class Disable {
    constructor(boxEl, styleConfig) {
        this.boxEl = boxEl;
        this.styleConfig = styleConfig;
        this.type = TYPE;
        this.currentCaptchaData = {}
    }
    init(captchaData, endCallback, loadSuccessCallback) {
        // 重载样式
        this.destroy();
        this.boxEl.append(getTemplate(this.styleConfig));
        this.el = this.boxEl.find("#captcha");
        // 绑定全局
        // window.currentCaptcha = this;
        // 载入验证码
        this.loadCaptchaForData(this, captchaData);
        this.endCallback = endCallback;
        if (loadSuccessCallback) {
            // 加载成功
            loadSuccessCallback(this);
        }
        return this;
    }

    destroy () {
        const existsCaptchaEl = this.boxEl.find("#captcha");
        if (existsCaptchaEl) {
            existsCaptchaEl.remove();
        }
    }
    loadCaptchaForData (that, data) {
        // 应用不可用/已关闭时不展示错误文案，保持卡片留白。
    }
}

export default Disable;
