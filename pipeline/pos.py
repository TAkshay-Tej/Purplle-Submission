import pandas as pd
from datetime import datetime, timezone

def load_pos(csv_path="Brigade_Bangalore_10_April_26_1bc6219c.csv"):
    df = pd.read_csv(csv_path)
    # Parse order_time into datetime (clip date is April 10, 2026)
    df["datetime"] = pd.to_datetime(
        "2026-04-10 " + df["order_time"], 
        format="%Y-%m-%d %H:%M:%S"
    ).dt.tz_localize("Asia/Kolkata").dt.tz_convert("UTC")
    return df

def get_transactions_in_window(pos_df, start_utc, end_utc):
    """
    Returns transactions that happened between start and end UTC.
    Used to check: did a purchase happen after this visitor was in billing?
    """
    mask = (pos_df["datetime"] >= start_utc) & (pos_df["datetime"] <= end_utc)
    return pos_df[mask]

def get_staff_names(pos_df):
    """
    Returns set of salesperson names from POS data.
    These are store staff — use to cross-check staff detection.
    """
    return set(pos_df["salesperson_name"].dropna().unique())