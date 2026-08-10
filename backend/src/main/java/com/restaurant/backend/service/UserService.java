package com.restaurant.backend.service;

import com.restaurant.backend.common.UserRole;
import com.restaurant.backend.dto.LoginVO;
import com.restaurant.backend.dto.MockLoginDTO;
import com.restaurant.backend.dto.UserVO;
import com.restaurant.backend.dto.WxLoginDTO;
import com.restaurant.backend.entity.User;
import com.restaurant.backend.exception.BusinessException;
import com.restaurant.backend.repository.UserRepository;
import com.restaurant.backend.util.JwtUtil;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class UserService {

    private final UserRepository userRepository;

    private final JwtUtil jwtUtil;

    private final WechatAuthService wechatAuthService;

    public UserService(
            UserRepository userRepository,
            JwtUtil jwtUtil,
            WechatAuthService wechatAuthService
    ) {

        this.userRepository = userRepository;
        this.jwtUtil = jwtUtil;
        this.wechatAuthService = wechatAuthService;

    }

    /**
     * 开发阶段模拟微信登录。
     *
     * openid 由前端测试代码直接提供。
     * 正式环境不能依赖此接口识别真实用户。
     */
    public LoginVO mockLogin(MockLoginDTO dto) {

        if (dto == null) {

            throw new BusinessException(
                    "登录参数不能为空"
            );

        }

        if (
                dto.getOpenid() == null
                        ||
                        dto.getOpenid().isBlank()
        ) {

            throw new BusinessException(
                    "openid不能为空"
            );

        }

        return loginOrRegister(
                dto.getOpenid(),
                dto.getNickname(),
                dto.getAvatar()
        );

    }

    /**
     * 真实微信小程序登录。
     *
     * 前端只传 wx.login() 返回的临时 code。
     * openid 必须由后端向微信服务器换取。
     */
    public LoginVO wxLogin(WxLoginDTO dto) {

        if (dto == null) {

            throw new BusinessException(
                    "微信登录参数不能为空"
            );

        }

        if (
                dto.getCode() == null
                        ||
                        dto.getCode().isBlank()
        ) {

            throw new BusinessException(
                    "微信登录code不能为空"
            );

        }

        String openid =
                wechatAuthService.getOpenid(
                        dto.getCode()
                );

        /*
         * wx.login 不会直接提供昵称和头像。
         * 首次注册时先使用默认昵称。
         */
        return loginOrRegister(
                openid,
                null,
                null
        );

    }

    /**
     * 统一处理：
     * 根据 openid 登录或自动注册。
     */
    private LoginVO loginOrRegister(
            String openid,
            String nickname,
            String avatar
    ) {

        if (openid == null || openid.isBlank()) {

            throw new BusinessException(
                    "openid不能为空"
            );

        }

        String normalizedOpenid =
                openid.trim();

        User user =
                userRepository.findByOpenid(
                        normalizedOpenid
                );

        /*
         * 第一次登录，自动创建用户。
         */
        if (user == null) {

            user = new User();

            user.setOpenid(
                    normalizedOpenid
            );

            if (hasText(nickname)) {

                user.setNickname(
                        nickname.trim()
                );

            } else {

                user.setNickname(
                        "微信顾客"
                );

            }

            if (hasText(avatar)) {

                user.setAvatar(
                        avatar.trim()
                );

            }

            /*
             * 所有首次微信登录用户
             * 默认只能是普通顾客。
             *
             * 商家和管理员角色必须由后台授权。
             */
            user.setRole(
                    UserRole.CUSTOMER
            );

            user =
                    userRepository.save(user);

        } else {

            /*
             * 模拟登录可以同步测试昵称和头像。
             * 真实微信静默登录没有这些资料，
             * 因此不会覆盖用户现有资料。
             */
            boolean changed = false;

            if (hasText(nickname)) {

                String newNickname =
                        nickname.trim();

                if (
                        !newNickname.equals(
                                user.getNickname()
                        )
                ) {

                    user.setNickname(
                            newNickname
                    );

                    changed = true;

                }

            }

            if (hasText(avatar)) {

                String newAvatar =
                        avatar.trim();

                if (
                        !newAvatar.equals(
                                user.getAvatar()
                        )
                ) {

                    user.setAvatar(
                            newAvatar
                    );

                    changed = true;

                }

            }

            if (changed) {

                user =
                        userRepository.save(user);

            }

        }

        return buildLoginVO(user);

    }

    /**
     * 构造前端登录结果。
     */
    private LoginVO buildLoginVO(User user) {

        String token =
                jwtUtil.generateToken(user);

        LoginVO loginVO =
                new LoginVO();

        loginVO.setToken(token);

        loginVO.setUser(
                convertVO(user)
        );

        return loginVO;

    }

    /**
     * 查询当前登录用户。
     */
    public UserVO getUserById(Long userId) {

        User user =
                userRepository
                        .findById(userId)
                        .orElseThrow(
                                () ->
                                        new BusinessException(
                                                "用户不存在"
                                        )
                        );

        return convertVO(user);

    }

    /**
     * 管理员查询全部用户。
     */
    public List<UserVO> getAllUsers() {

        return userRepository
                .findAllByOrderByIdAsc()
                .stream()
                .map(this::convertVO)
                .toList();

    }

    /**
     * 管理员修改用户角色。
     */
    public UserVO updateUserRole(
            Long targetUserId,
            Integer newRole,
            Long currentAdminId
    ) {

        if (targetUserId == null) {

            throw new BusinessException(
                    "用户ID不能为空"
            );

        }

        if (newRole == null) {

            throw new BusinessException(
                    "用户角色不能为空"
            );

        }

        if (
                newRole != UserRole.CUSTOMER
                        &&
                        newRole != UserRole.MERCHANT
                        &&
                        newRole != UserRole.ADMIN
        ) {

            throw new BusinessException(
                    "用户角色参数错误"
            );

        }

        if (targetUserId.equals(currentAdminId)) {

            throw new BusinessException(
                    "不能修改自己的角色"
            );

        }

        User user =
                userRepository
                        .findById(targetUserId)
                        .orElseThrow(
                                () ->
                                        new BusinessException(
                                                "用户不存在"
                                        )
                        );

        user.setRole(newRole);

        User savedUser =
                userRepository.save(user);

        return convertVO(savedUser);

    }

    /**
     * 将 User 实体转换为 UserVO。
     */
    private UserVO convertVO(User user) {

        UserVO vo = new UserVO();

        vo.setId(
                user.getId()
        );

        vo.setOpenid(
                user.getOpenid()
        );

        vo.setNickname(
                user.getNickname()
        );

        vo.setAvatar(
                user.getAvatar()
        );

        vo.setRole(
                user.getRole()
        );

        vo.setRoleName(
                UserRole.getName(
                        user.getRole()
                )
        );

        vo.setCreateTime(
                user.getCreateTime()
        );

        return vo;

    }

    private boolean hasText(String text) {

        return text != null
                &&
                !text.isBlank();

    }

}