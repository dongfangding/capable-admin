package com.ddf.boot.capableadmin.facade;

import com.ddf.boot.capableadmin.infra.util.CapableAdminUtils;
import com.ddf.boot.capableadmin.model.dto.LoginNoticeData;
import com.ddf.boot.common.alarm.dispatcher.AlarmDispatcher;
import com.ddf.boot.common.alarm.enums.AlarmLevel;
import com.ddf.boot.common.alarm.enums.AlarmScene;
import com.ddf.boot.common.alarm.model.AlarmMessage;
import com.ddf.boot.common.core.helper.EnvironmentHelper;
import com.ddf.boot.common.mvc.util.WebUtil;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * <p>登录成功告警门面。</p>
 * <p>
 * 通过 ddf-common-alarm 的 {@link AlarmDispatcher} 向 Lark 机器人推送登录人相关信息。
 * 告警链路上的任何异常都只记录日志、不向外抛出，避免登录主流程（带事务回滚）被告警失败拖垮。
 * </p>
 *
 * @author Snowball
 * @version 1.0
 * @since 2026/12/24 16:23
 */
@RequiredArgsConstructor
@Slf4j
@Component
public class LoginAlarmFacade {

	/**
	 * Lark 机器人路由键，必须与 application.yml 中
	 * customizer.infra.alarm.lark.mapping-exception 的 key 完全一致
	 */
	public static final String ROUTE_KEY = "capable-admin-login";

	private static final String TITLE = "登录成功通知";

	private static final DateTimeFormatter LOGIN_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

	private final AlarmDispatcher alarmDispatcher;

	private final EnvironmentHelper environmentHelper;

	/**
	 * 推送登录成功告警。
	 * <p>
	 * 任何 {@link Throwable}（含 {@link Error}）一律吞掉并记录日志，保证登录流程不受告警影响。
	 * 登录方法带 {@code @Transactional(rollbackFor = Exception.class)}，而 Spring 默认也回滚
	 * {@code Error}，所以这里必须捕获 {@code Throwable} 而不只是 {@code Exception}，
	 * 否则一次 {@code NoClassDefFoundError} 就能把登录事务回滚掉。
	 * </p>
	 *
	 * @param loginNoticeData 登录人信息
	 */
	public void pushLoginAlarm(LoginNoticeData loginNoticeData) {
		try {
			alarmDispatcher.dispatchAsync(buildAlarmMessage(loginNoticeData));
		} catch (Throwable e) {
			log.error("推送登录告警失败, userId: {}", loginNoticeData == null ? null : loginNoticeData.getUserId(), e);
		}
	}

	/**
	 * 构建结构化登录告警消息。
	 * <p>
	 * 使用 overview + sections 组织字段，Lark 侧才会渲染成交互卡片；
	 * 若只填 lines，会退化成 Post 富文本。
	 * </p>
	 *
	 * @param loginNoticeData 登录人信息
	 * @return 告警消息
	 */
	private AlarmMessage buildAlarmMessage(LoginNoticeData loginNoticeData) {
		final Long userId = loginNoticeData == null ? null : loginNoticeData.getUserId();
		final String username = loginNoticeData == null ? null : loginNoticeData.getUsername();
		final String nickname = loginNoticeData == null ? null : loginNoticeData.getNickname();
		final String loginIp = WebUtil.getHost();
		final String loginAddress = CapableAdminUtils.getAddressByIp(loginIp);
		final String applicationName = environmentHelper.getApplicationName();
		final String loginTime = LocalDateTime.now().format(LOGIN_TIME_FORMATTER);

		return AlarmMessage.builder()
				.title(TITLE)
				.scene(AlarmScene.BIZ_RESOURCE)
				.level(AlarmLevel.INFO)
				.routeKey(ROUTE_KEY)
				.overview(List.of(
						AlarmMessage.Field.of("用户ID", userId == null ? null : String.valueOf(userId)),
						AlarmMessage.Field.of("用户名", normalize(username)),
						AlarmMessage.Field.of("昵称", normalize(nickname))))
				.sections(List.of(
						AlarmMessage.Section.ofFieldRows("登录详情", List.of(
								List.of(
										AlarmMessage.Field.of("登录IP", normalize(loginIp)),
										AlarmMessage.Field.of("IP归属地", normalize(loginAddress))),
								List.of(
										AlarmMessage.Field.of("登录时间", loginTime),
										AlarmMessage.Field.of("应用名", normalize(applicationName)))))))
				.atAll(false)
				// dedupKey 留空：跳过静默窗口判定，保证每次登录都推送
				.dedupKey(null)
				.build();
	}

	/**
	 * 归一化展示值：空白值交给 {@link AlarmMessage.Field} 统一渲染成 "-"。
	 *
	 * @param value 原始值
	 * @return 归一化后的值，空白时返回 null
	 */
	private static String normalize(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}
}
