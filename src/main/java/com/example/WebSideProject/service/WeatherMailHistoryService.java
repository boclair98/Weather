package com.example.WebSideProject.service;

import com.example.WebSideProject.Enum.MailSendStatus;
import com.example.WebSideProject.Enum.WeatherPeriod;
import com.example.WebSideProject.dto.WeatherDto;
import com.example.WebSideProject.dto.WeatherMailHistoryDto;
import com.example.WebSideProject.entity.User;
import com.example.WebSideProject.entity.WeatherMailHistory;
import com.example.WebSideProject.repository.WeatherMailHistoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class WeatherMailHistoryService {

    private final WeatherMailHistoryRepository weatherMailHistoryRepository;
    private final com.example.WebSideProject.repository.UserRepository users;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordSuccess(User user, WeatherDto weather) {
        save(user, weather, deliveryPeriod(weather), MailSendStatus.SUCCESS, null);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(User user, WeatherDto weather, Exception exception) {
        save(user, weather, deliveryPeriod(weather), MailSendStatus.FAILED, getErrorMessage(exception));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordUnknown(User user, WeatherDto weather, Exception exception) {
        save(user, weather, deliveryPeriod(weather), MailSendStatus.UNKNOWN, getErrorMessage(exception));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordPreparationFailure(User user, WeatherPeriod period, Exception exception) {
        save(user, null, period, MailSendStatus.FAILED, getErrorMessage(exception));
    }

    /** Persist the failure together with the slot claim, under the gate's existing row lock. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordExpiredSlot(User user, WeatherPeriod period) {
        weatherMailHistoryRepository.save(WeatherMailHistory.builder().userEmail(user.getEmail())
                .locationName(user.getLocationName()).period(period).status(MailSendStatus.FAILED)
                .errorMessage("예약 발송 준비 시간 초과").build());
    }

    public List<WeatherMailHistoryDto.Response> getRecentHistories(String email) {
        List<WeatherMailHistory> histories = email == null || email.isBlank()
                ? weatherMailHistoryRepository.findTop50ByOrderBySentAtDesc()
                : weatherMailHistoryRepository.findTop50ByUserEmailOrderBySentAtDesc(email);

        return histories.stream()
                .map(WeatherMailHistoryDto.Response::from)
                .toList();
    }

    private WeatherPeriod deliveryPeriod(WeatherDto weather) {
        if ("첫 브리핑".equals(weather.getPeriodLabel())) {
            return WeatherPeriod.at(java.time.LocalTime.now(java.time.ZoneId.of("Asia/Seoul")));
        }
        return WeatherPeriod.fromLabel(weather.getPeriodLabel());
    }

    private void save(User user, WeatherDto weather, WeatherPeriod period, MailSendStatus status, String errorMessage) {
        if (users.lockById(user.getId()).filter(current -> current.getEmail().equals(user.getEmail())).isEmpty()) {
            return;
        }
        weatherMailHistoryRepository.save(WeatherMailHistory.builder()
                .userEmail(user.getEmail())
                .locationName(user.getLocationName())
                .period(period)
                .status(status)
                .forecastDate(weather == null ? null : weather.getDate())
                .forecastTime(weather == null ? null : weather.getTime())
                .errorMessage(errorMessage)
                .build());
    }

    private String getErrorMessage(Exception exception) {
        return exception == null ? "전송 상태 미확인" : exception.getClass().getSimpleName();
    }
}
