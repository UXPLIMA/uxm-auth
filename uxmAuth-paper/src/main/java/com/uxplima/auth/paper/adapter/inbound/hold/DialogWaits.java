package com.uxplima.auth.paper.adapter.inbound.hold;

import java.util.Optional;
import java.util.UUID;

import com.uxplima.auth.adapter.outbound.AuthSettings;
import com.uxplima.uxmlib.text.message.MessageKey;

public interface DialogWaits {

    Optional<String> address(UUID connection);

    boolean waitsAs(String name);

    boolean letIn(UUID connection, AuthSettings.Moment moment);

    boolean sendAway(UUID connection, MessageKey reason);
}
