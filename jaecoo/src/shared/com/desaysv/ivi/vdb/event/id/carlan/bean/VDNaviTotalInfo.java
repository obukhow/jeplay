package com.desaysv.ivi.vdb.event.id.carlan.bean;

import android.os.Bundle;
import android.os.Parcel;
import android.os.Parcelable;
import com.desaysv.ivi.vdb.event.VDEvent;

/**
 * Route-level remaining distance / time / ETA (CarLan event 721700).
 * Parcel field order matches Desay SDK {@code VDNaviTotalInfo}.
 */
public class VDNaviTotalInfo implements Parcelable {
    public static final String PAYLOAD_KEY = "data";
    public static final int EVENT_ID = 721700;

    public static final Creator<VDNaviTotalInfo> CREATOR = new Creator<VDNaviTotalInfo>() {
        @Override
        public VDNaviTotalInfo createFromParcel(Parcel in) {
            return new VDNaviTotalInfo(in);
        }

        @Override
        public VDNaviTotalInfo[] newArray(int size) {
            return new VDNaviTotalInfo[size];
        }
    };

    private String ArrivalTime;
    private int DistanceUint;
    private int RemDistance;
    private int RemDistanceUint;
    private int TimeLeft;
    private int TotalDistance;

    public VDNaviTotalInfo() {
        DistanceUint = 0;
    }

    public VDNaviTotalInfo(Parcel parcel) {
        DistanceUint = 0;
        TotalDistance = parcel.readInt();
        DistanceUint = parcel.readInt();
        RemDistance = parcel.readInt();
        RemDistanceUint = parcel.readInt();
        TimeLeft = parcel.readInt();
        ArrivalTime = parcel.readString();
    }

    public static VDEvent createEvent(VDNaviTotalInfo info) {
        Bundle bundle = new Bundle();
        bundle.setClassLoader(VDNaviTotalInfo.class.getClassLoader());
        bundle.putParcelable(PAYLOAD_KEY, info);
        return new VDEvent(EVENT_ID, bundle);
    }

    public void setTotalDistance(int meters) {
        TotalDistance = meters;
    }

    public void setDistanceUint(int unit) {
        DistanceUint = unit;
    }

    public void setRemDistance(int meters) {
        RemDistance = meters;
    }

    public void setRemDistanceUint(int unit) {
        RemDistanceUint = unit;
    }

    public void setTimeLeft(int seconds) {
        TimeLeft = seconds;
    }

    public void setArrivalTime(String arrivalTime) {
        ArrivalTime = arrivalTime;
    }

    public int getTotalDistance() {
        return TotalDistance;
    }

    public int getDistanceUint() {
        return DistanceUint;
    }

    public int getRemDistance() {
        return RemDistance;
    }

    public int getRemDistanceUint() {
        return RemDistanceUint;
    }

    public int getTimeLeft() {
        return TimeLeft;
    }

    public String getArrivalTime() {
        return ArrivalTime;
    }

    @Override
    public int describeContents() {
        return 0;
    }

    @Override
    public void writeToParcel(Parcel parcel, int flags) {
        parcel.writeInt(TotalDistance);
        parcel.writeInt(DistanceUint);
        parcel.writeInt(RemDistance);
        parcel.writeInt(RemDistanceUint);
        parcel.writeInt(TimeLeft);
        parcel.writeString(ArrivalTime);
    }
}
