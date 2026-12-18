package com.example.reizutaimurain.service;

import com.example.reizutaimurain.dto.FollowResponse;
import com.example.reizutaimurain.repository.FollowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * フォロー（F8-1・F8-2）。何度呼んでも結果が同じになるようにする（docs/api.md「A19・A20」）。
 * 自分自身は 400、ユーザーがいなければ 404
 */
@Service
public class FollowService {

    private final FollowMapper followMapper;
    private final UserService userService;

    public FollowService(FollowMapper followMapper, UserService userService) {
        this.followMapper = followMapper;
        this.userService = userService;
    }

    @Transactional
    public FollowResponse follow(long userId, String username) {
        long followeeId = targetId(userId, username);
        followMapper.insert(userId, followeeId);
        return state(userId, followeeId);
    }

    @Transactional
    public FollowResponse unfollow(long userId, String username) {
        long followeeId = targetId(userId, username);
        followMapper.delete(userId, followeeId);
        return state(userId, followeeId);
    }

    private long targetId(long userId, String username) {
        long id = userService.findId(username);
        if (id == userId) {
            throw new InvalidInputException("自分自身はフォローできません");
        }
        return id;
    }

    private FollowResponse state(long userId, long followeeId) {
        return new FollowResponse(followMapper.exists(userId, followeeId), followMapper.countFollowers(followeeId));
    }
}
