import "../common/common.scss"
import "./slider.scss"
import {
    Dom,
    CommonCaptcha,
    closeTips,
    down,
    initConfig,
    showTips,
    destroyEvent
} from "../common/common.js"

/**
 * 滑动验证码
 */

const TYPE = "SLIDER"
function getTemplate(styleConfig) {
    return `
<div id="captcha" class="captcha-slider">
    <div class="content">
        <div class="bg-img-div">
            <img id="captcha-slider-bg-img" src="" alt/>
            <canvas id="captcha-slider-bg-canvas"></canvas>
            <div id="captcha-slider-bg-div"></div>
        </div>
        <div class="slider-img-div" id="captcha-slider-img-div">
            <img id="captcha-slider-move-img" src="" alt/>
        </div>
        <div class="captcha-tips" id="captcha-tips"></div>
    </div>
    <div class="slider-move">
        <div class="slider-move-track">
            <span class="slider-move-text">${styleConfig.i18n.slider_title}</span>
            <div id="captcha-slider-move-track-mask"></div>
            <div class="slider-move-shadow"></div>
        </div>
        <div class="slider-move-btn" id="captcha-slider-move-btn">
        </div>
    </div>
</div>
`
}

class Slider extends CommonCaptcha{
    constructor(boxEl, styleConfig) {
        super();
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
        this.loadStyle();
        // 按钮绑定事件
        this.el.find("#captcha-slider-move-btn").mousedown(down.bind(null,this));
        this.el.find("#captcha-slider-move-btn").touchstart( down.bind(null,this));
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
    showTips(msg, type,callback) {
        showTips(this.el, msg,type, callback)
    }
    closeTips(callback) {
        closeTips(this.el, callback)
    }

    destroy () {
        const existsCaptchaEl = this.boxEl.children("#captcha");
        if (existsCaptchaEl) {
            existsCaptchaEl.remove();
        }
        destroyEvent();
    }
    doMove() {
        const moveX = this.currentCaptchaData.moveX;
        this.el.find("#captcha-slider-move-btn").css("transform", "translate(" + moveX + "px, 0px)")
        this.el.find("#captcha-slider-img-div").css("transform", "translate(" + moveX + "px, 0px)")
        // 进度条宽度 = 位移 + 滑块直径：右端圆角整段落在滑块圆形之下，
        // 否则圆角会从滑块左侧露出来，看起来像"断档"
        this.el.find("#captcha-slider-move-track-mask").css("width", (moveX + 40) + "px")
    }
    loadStyle () {
        let sliderImg = "";
        let moveTrackMaskBorderColor = "#00f4ab";
        let moveTrackMaskBgColor = "#a9ffe5";
        const styleConfig = this.styleConfig;
        if (styleConfig) {
            sliderImg = styleConfig.btnUrl;
            moveTrackMaskBgColor = styleConfig.moveTrackMaskBgColor;
            moveTrackMaskBorderColor = styleConfig.moveTrackMaskBorderColor;
        }
        this.el.find(".slider-move .slider-move-btn").css("background-image", sliderImg ? "url(" + sliderImg + ")" : "none");
        // this.el.find("#captcha-slider-move-track-font").text(title);
        this.el.find("#captcha-slider-move-track-mask").css("border-color", moveTrackMaskBorderColor);
        this.el.find("#captcha-slider-move-track-mask").css("background-color", moveTrackMaskBgColor);
    }
    loadCaptchaForData (that, data) {
        const bgImg = that.el.find("#captcha-slider-bg-img");
        const sliderImg = that.el.find("#captcha-slider-move-img");
        bgImg.attr("src", data.data.backgroundImage);
        sliderImg.attr("src", data.data.templateImage);
        bgImg.on("load",() => {
            const end = Math.max(1, that.el.find(".slider-move-track").width() - that.el.find(".slider-move-btn").width() + 5);
            that.currentCaptchaData = initConfig(bgImg.width(), bgImg.height(), sliderImg.width(), sliderImg.height(), end);
            that.currentCaptchaData.currentCaptchaId = data.data.id;
        });
    }
}

export default Slider;
