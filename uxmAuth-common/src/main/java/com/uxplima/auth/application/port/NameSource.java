package com.uxplima.auth.application.port;

import com.uxplima.auth.domain.name.PlayerName;
import com.uxplima.auth.domain.premium.PremiumAnswer;

@FunctionalInterface
public interface NameSource {

    PremiumAnswer ask(PlayerName name);
}
