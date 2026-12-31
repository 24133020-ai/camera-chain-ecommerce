package com.camerachain.service.user;

import com.camerachain.dto.AddressForm;
import com.camerachain.dto.ProfileForm;
import com.camerachain.entity.User;
import com.camerachain.entity.UserAddress;
import java.util.List;

public interface ProfileService {
    User getUser(Long id);
    User getPublicUser(Long id);
    void updateProfile(Long userId, ProfileForm form);
    List<UserAddress> addresses(Long userId);
    UserAddress getAddress(Long userId, Long addressId);
    void saveAddress(Long userId, AddressForm form);
    void deleteAddress(Long userId, Long addressId);
    void setDefaultAddress(Long userId, Long addressId);
}
