package com.helphub.java.model;

import com.google.gson.annotations.SerializedName;

import java.io.Serializable;

public class ServiceVehicleType implements Serializable {
    @SerializedName("vehicle_type")
    public String vehicleType;
}
