package cn.cikian.captcha.validator.common.model.dto;

import cn.cikian.captcha.validator.common.constant.TrackTypeConstant;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * <p>
 * 图片验证码滑动轨迹
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@Data
public class ImageCaptchaTrack {

    /** 背景图片宽度. */
    private Integer bgImageWidth;
    /** 背景图片高度. */
    private Integer bgImageHeight;
    /** 模板图片宽度. */
    private Integer templateImageWidth;
    /** 模板图片高度. */
    private Integer templateImageHeight;
    /** 滑动开始时间. */
    private Long startTime;
    /** 滑动结束时间. */
    private Long stopTime;
    private Integer left;
    private Integer top;
    /** 滑动的轨迹. */
    private List<Track> trackList;
    /** 扩展数据，用户传输加密数据等.*/
    private Object data;
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Track {
        /** x. */
        private Float x;
        /** y. */
        private Float y;
        /** 时间. */
        private Float t;
        /** 类型. */
        private String type = TrackTypeConstant.MOVE;
    }
}
