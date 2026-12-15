package com.uxplima.auth.application.port;

import java.util.UUID;
import java.util.function.UnaryOperator;

import com.uxplima.auth.domain.mail.SendTally;

public interface MailSends {

    SendTally change(UUID account, Emails.Purpose purpose, UnaryOperator<SendTally> change);
}
