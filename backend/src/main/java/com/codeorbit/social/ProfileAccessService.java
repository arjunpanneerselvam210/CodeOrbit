package com.codeorbit.social;

import org.springframework.stereotype.Service;

/** The common decision point for profile section access. */
@Service
public class ProfileAccessService {
    public enum AccountType { PUBLIC, PRIVATE }
    public enum Visibility { EVERYONE, FOLLOWERS, ONLY_ME }

    public boolean canView(boolean owner, boolean acceptedFollower, AccountType account, Visibility visibility) {
        if (owner) return true;
        if (account == AccountType.PRIVATE && !acceptedFollower) return false;
        return switch (visibility) {
            case EVERYONE -> true;
            case FOLLOWERS -> acceptedFollower;
            case ONLY_ME -> false;
        };
    }
}
