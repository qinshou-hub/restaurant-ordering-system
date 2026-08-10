package com.restaurant.backend.repository;


import com.restaurant.backend.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface UserRepository
        extends JpaRepository<User,Long>{


    User findByOpenid(String openid);

    List<User> findAllByOrderByIdAsc();

}