import time
import requests

from rich.console import Console
from rich.live import Live
from rich.table import Table

API = "http://localhost:8080"

console = Console()

def build_table():

    stores = [
        "STORE_BLR_002",
        "STORE_HYD_001"
    ]

    table = Table(title="Store Intelligence Live Dashboard")

    table.add_column("Store")
    table.add_column("Visitors")
    table.add_column("Conversion")
    table.add_column("Queue")
    table.add_column("Billing Visitors")

    for store in stores:

        try:
            r = requests.get(
                f"{API}/stores/{store}/metrics",
                timeout=3
            )

            m = r.json()

            table.add_row(
                store,
                str(m["unique_visitors"]),
                f"{m['conversion_rate']*100:.1f}%",
                str(m["current_queue_depth"]),
                str(m["total_billing_visitors"])
            )

        except Exception:
            table.add_row(
                store,
                "-",
                "-",
                "-",
                "-"
            )

    return table


with Live(build_table(), refresh_per_second=1) as live:

    while True:
        live.update(build_table())
        time.sleep(2)
