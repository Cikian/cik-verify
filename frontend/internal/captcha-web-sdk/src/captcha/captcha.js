import "./captcha.scss"
import Slider from "./slider/slider"
import Rotate from "./rotate/rotate";
import Concat from "./concat/concat";
import Disable from "./disable/disable";
import WordImageClick from "./word_image_click/word_image_click";
import {CaptchaConfig, wrapConfig, wrapStyle} from "./config/config";
import {clearAllPreventDefault} from "./common/common";
import Pow from "@/captcha/pow/pow";
const template = (style) =>
    `
    <div id="captcha-parent">
        <div class="captcha-header">
            <div class="captcha-brand">
                <span class="captcha-shield" aria-hidden="true">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                        <path d="M12 3 19 6v5.2c0 4.5-2.9 7.6-7 9.3-4.1-1.7-7-4.8-7-9.3V6l7-3Z"/>
                        <path d="m9 12 2 2 4-4"/>
                    </svg>
                </span>
                <img class="captcha-logo" id="captcha-logo" src="" alt="">
                <span class="captcha-title">${style.i18n.pow_title}</span>
            </div>
            <div class="captcha-actions">
                <button type="button" class="captcha-icon-btn" id="captcha-slider-refresh-btn">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                        <path d="M20 11a8 8 0 1 0-2.3 6.7"/>
                        <path d="M20 4v7h-7"/>
                    </svg>
                </button>
                <button type="button" class="captcha-icon-btn" id="captcha-slider-close-btn">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" aria-hidden="true">
                        <path d="M6 6l12 12M18 6 6 18"/>
                    </svg>
                </button>
            </div>
        </div>
        <div id="captcha-bg-img"></div>
        <div id="captcha-box">
            <div id="captcha-loading" class="loading" role="status" aria-live="polite">
                <span class="loading-mark" aria-hidden="true">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                        <path d="M12 3 19 6v5.2c0 4.5-2.9 7.6-7 9.3-4.1-1.7-7-4.8-7-9.3V6l7-3Z"/>
                    </svg>
                </span>
                <span class="loading-track" aria-hidden="true"><span class="loading-bar"></span></span>
                <span class="loading-text">${style.i18n.pow_loading}</span>
            </div>
        </div>
    </div>
    `;

function createCaptchaByType(type, tac) {
    const box = tac.config.domBindEl.find("#captcha-box");
    const styleConfig = tac.style;
    switch (type) {
        case "SLIDER":
            return new Slider(box, styleConfig);
        case "ROTATE":
            return new Rotate(box, styleConfig);
        case "CONCAT":
            return new Concat(box, styleConfig);
        case "WORD_IMAGE_CLICK":
            return new WordImageClick(box, styleConfig);
        case "DISABLED":
            return new Disable(box, styleConfig);
        case "POW":
            return new Pow(box, styleConfig);
        default:
            return null;
    }
}
class TianAiCaptcha {
    constructor(config, style) {
        this.config = wrapConfig(config);
        if (this.config.btnRefreshFun) {
            this.btnRefreshFun = this.config.btnRefreshFun;
        }
        if (this.config.btnCloseFun) {
            this.btnCloseFun = this.config.btnCloseFun;
        }
        this.style = wrapStyle(style);
    }

    init() {
        this.destroyWindow();
        this.config.domBindEl.append(template(this.style));
        this.domTemplate = this.config.domBindEl.find("#captcha-parent");
        clearAllPreventDefault(this.domTemplate);
        this.loadStyle();
        // 国际化按钮提示
        this.config.domBindEl.find("#captcha-slider-refresh-btn")
            .attr("title", this.style.i18n.refresh_title)
            .attr("aria-label", this.style.i18n.refresh_title);
        this.config.domBindEl.find("#captcha-slider-close-btn")
            .attr("title", this.style.i18n.close_title)
            .attr("aria-label", this.style.i18n.close_title);
        // 绑定按钮事件
        this.config.domBindEl.find("#captcha-slider-refresh-btn").click((el) => {
            this.btnRefreshFun(el, this);
        });
        this.config.domBindEl.find("#captcha-slider-close-btn").click((el) => {
            this.btnCloseFun(el, this);
        });
        // 加载验证码
        this.reloadCaptcha();
        return this;
    }

    btnRefreshFun(el, tac) {
        tac.reloadCaptcha();
    }
    btnCloseFun(el, tac) {
        tac.destroyWindow();
    }
    reloadCaptcha() {
        this.showLoading();
        this.destroyCaptcha(() => {
            this.createCaptcha();
        })
    }
    showLoading() {
        this.config.domBindEl.find("#captcha-loading").css("display", "flex");
    }

    closeLoading() {
        this.config.domBindEl.find("#captcha-loading").css("display", "none");
    }

    loadStyle() {
        // 设置样式
        const bgUrl = this.style.bgUrl;
        const logoUrl = this.style.logoUrl;
        if (bgUrl) {
            // 背景图片
            this.config.domBindEl.find("#captcha-bg-img").css("background-image", "url(" + bgUrl + ")");
        }
        const header = this.config.domBindEl.find(".captcha-header");
        const logo = this.config.domBindEl.find("#captcha-logo");
        if (logoUrl && logoUrl !== "") {
            logo.attr("src", logoUrl);
            logo.css("display", "block");
            header.addClass("captcha-header--has-logo");
        } else {
            logo.css("display", "none");
            header.removeClass("captcha-header--has-logo");
        }
    }

    destroyWindow() {
        if (this.C) {
            this.C.destroy();
            this.C = undefined;
        }
        if (this.domTemplate) {
            this.domTemplate.remove();
        }
    }

    openCaptcha() {
        setTimeout(() => {

            this.C.el.css("transform", "translateX(0)")
        }, 10)
    }

    createCaptcha() {
        this.config.requestCaptchaData().then(data => {
            this.closeLoading();
            if (!data.code) {
                throw new Error("[TAC] 后台验证码接口数据错误!!!");
            }
            let captchaType = data.code === 200 ? data.data?.type : "DISABLED"
            const captcha = createCaptchaByType(captchaType, this);
            if (captcha == null) {
                throw new Error("[TAC] 未知的验证码类型[" + captchaType + "]");
            }
            captcha.init(data, (d, c) => {
                // 验证
                const currentCaptchaData = c.currentCaptchaData;
                const data = {
                    bgImageWidth: currentCaptchaData.bgImageWidth,
                    bgImageHeight: currentCaptchaData.bgImageHeight,
                    templateImageWidth: currentCaptchaData.templateImageWidth,
                    templateImageHeight: currentCaptchaData.templateImageHeight,
                    startTime: currentCaptchaData.startTime.getTime(),
                    stopTime: currentCaptchaData.stopTime.getTime(),
                    trackList: currentCaptchaData.trackList,
                    data:currentCaptchaData.customData
                };
                if (c.type === 'ROTATE_DEGREE' || c.type === 'ROTATE') {
                    data.bgImageWidth = c.currentCaptchaData.end;
                }
                if (currentCaptchaData.data) {
                    data.data = currentCaptchaData.data;
                }
                // 清空
                const id = c.currentCaptchaData.currentCaptchaId;
                c.currentCaptchaData = undefined;
                // 调用验证接口
                this.config.validCaptcha(id, data, c, this)
            })
            this.C = captcha;
            this.openCaptcha()
        });
    }

    destroyCaptcha(callback) {
        if (this.C) {
            this.C.el.css("transform", "translateX(300px)")
            setTimeout(() => {
                this.C.destroy();
                if (callback) {
                    callback();
                }
            }, 500)
        } else {
            callback();
        }
    }


}

export {TianAiCaptcha, CaptchaConfig}
