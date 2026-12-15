package com.uxplima.auth.application.port;

import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;

import com.uxplima.auth.domain.protection.AddressTally;

public interface AccountTallies {

    Optional<AddressTally> find(UUID account);

    AddressTally change(UUID account, UnaryOperator<AddressTally> change);

    void clear(UUID account);
}
