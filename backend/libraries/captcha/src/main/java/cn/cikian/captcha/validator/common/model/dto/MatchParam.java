package cn.cikian.captcha.validator.common.model.dto;

import cn.cikian.captcha.common.AnyMap;
import cn.cikian.captcha.common.ParamKey;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * <p>
 * 验证码校验参数
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@Data
@NoArgsConstructor
public class MatchParam extends AnyMap {
    private static final ParamKey<ImageCaptchaTrack> track = () -> "track";

    private static final ParamKey<Drives> drives = () -> "drives";


    public ImageCaptchaTrack getTrack() {
        return getParam(MatchParam.track);
    }

    public Drives getDrives() {
        return getParam(MatchParam.drives);
    }

    public void setTrack(ImageCaptchaTrack track) {
        addParam(MatchParam.track, track);
    }

    public void setDrives(Drives drives) {
        addParam(MatchParam.drives, drives);
    }

    public MatchParam(ImageCaptchaTrack track) {
        this.setTrack(track);
    }

    public MatchParam(ImageCaptchaTrack track, Drives drives) {
        this.setTrack(track);
        this.setDrives(drives);
    }

}
