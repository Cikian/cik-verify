export default {
    // 滑块按钮不再使用位图，由 CSS 绘制圆形箭头；保留该字段以兼容宿主自定义
    btnUrl: "",
    // 拖动进度填充颜色
    moveTrackMaskBgColor: "#5b6cff",
    // 拖动进度边框颜色
    moveTrackMaskBorderColor: "#5b6cff",
    // 文字提示（可被 @cikian/captcha-web 的 locale/messages 覆盖）
    i18n: {
        tips_success: "验证成功，耗时%s秒",
        tips_error: "验证失败，请重新尝试!",
        tips_4001: "验证码已失效，请重新验证",
        tips_network_error: "网络异常，请稍后重试",
        slider_title: "拖动滑块完成拼图",
        concat_title: "拖动滑块完成拼图",
        image_click_title: "请依次点击:",
        image_click_confirm: "确定",
        rotate_title: "拖动滑块完成拼图",
        pow_title: "安全验证",
        pow_loading: "正在验证中...",
        disable_title: "验证码已关闭",
        close_title: "关闭验证码",
        refresh_title: "刷新验证码",
        // TITLE 大小
        slider_title_size: "15px",
        concat_title_size: "15px",
        image_click_title_size: "20px",
        rotate_title_size: "15px",
        pow_title_size: "16px",
        disable_title_size: "15px",
    }

}
