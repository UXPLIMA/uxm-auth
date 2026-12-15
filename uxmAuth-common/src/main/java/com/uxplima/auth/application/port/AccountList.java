package com.uxplima.auth.application.port;

import java.util.List;

import com.uxplima.auth.domain.account.Account;

@FunctionalInterface
public interface AccountList {

    List<Account> all();
}
