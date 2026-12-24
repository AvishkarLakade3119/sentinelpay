"""Train, record the run in MLflow, and move the champion alias only if PR-AUC holds up."""
import joblib
import json
import mlflow
import mlflow.sklearn
from mlflow import MlflowClient

import train

NAME = "fraud-detector"

def main():
    train.main()  # writes artifacts/ and stops if the local regression gate fails
    meta = json.loads((train.ART / "metadata.json").read_text())
    metrics = {k: v for k, v in meta["test_metrics"].items() if k != "confusion_matrix"}

    mlflow.set_tracking_uri("sqlite:///mlflow.db")
    mlflow.set_experiment("sentinelpay-fraud")
    client = MlflowClient()
    with mlflow.start_run():
        mlflow.log_params({"model": meta["model"], "data": meta["data"], "data_sha256": meta["data_sha256"]})
        mlflow.log_metrics(metrics)
        mlflow.log_artifact(str(train.ART / "metadata.json"))
        info = mlflow.sklearn.log_model(joblib.load(train.ART / "model.joblib"), name="model",
                                        registered_model_name=NAME, serialization_format="cloudpickle")
    version = info.registered_model_version

    try:
        champion = client.get_model_version_by_alias(NAME, "champion")
        best = client.get_run(champion.run_id).data.metrics["pr_auc"]
    except mlflow.exceptions.MlflowException:
        best = None
    if train.gate(metrics["pr_auc"], best):
        client.set_registered_model_alias(NAME, "champion", version)
        print(f"Version {version} is now champion")
    else:
        print(f"Version {version} registered, champion unchanged")

if __name__ == "__main__":
    main()
